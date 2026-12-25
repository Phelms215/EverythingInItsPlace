package phelms.eiip.gametest;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/**
 * Writes frames as a GIF that loops forever. All frames share one palette, and each one only holds
 * the pixels that changed, so still parts neither flicker nor take space.
 */
final class LoopingGif {
	private static final int COLORS = 255;
	private static final int SAME = COLORS;

	private LoopingGif() {}

	/** @param hundredths how long each frame stays, in hundredths of a second */
	static void write(Path file, List<BufferedImage> frames, int hundredths) throws IOException {
		int width = frames.getFirst().getWidth();
		int height = frames.getFirst().getHeight();
		List<int[]> pixels = frames.stream().map(f -> f.getRGB(0, 0, width, height, null, 0, width)).toList();
		Map<Integer, Integer> counts = new HashMap<>();
		pixels.forEach(frame -> Arrays.stream(frame).forEach(p -> counts.merge(p & 0xFFFFFF, 1, Integer::sum)));
		int[] palette = palette(counts);
		Map<Integer, Integer> indices = new HashMap<>();
		counts.keySet().forEach(color -> indices.put(color, nearest(palette, color)));

		ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		Files.deleteIfExists(file);
		try (ImageOutputStream out = ImageIO.createImageOutputStream(file.toFile())) {
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			int[] before = new int[width * height];
			Arrays.fill(before, -1);
			int waiting = 0;
			Rectangle area = null;
			BufferedImage image = null;
			for (int[] frame : pixels) {
				int[] now = Arrays.stream(frame).map(p -> indices.get(p & 0xFFFFFF)).toArray();
				Rectangle changed = changed(before, now, width);
				if (changed != null) {
					if (image != null) {
						writer.writeToSequence(new IIOImage(image, null, metadata(writer, image, area, waiting)), null);
					}
					image = difference(before, now, width, changed, palette);
					area = changed;
					waiting = 0;
				}
				waiting += hundredths;
				before = now;
			}
			writer.writeToSequence(new IIOImage(image, null, metadata(writer, image, area, waiting)), null);
			writer.endWriteSequence();
		} finally {
			writer.dispose();
		}
	}

	/** Median cut: splits the box of colours with the widest channel until there are enough boxes. */
	private static int[] palette(Map<Integer, Integer> counts) {
		List<List<Integer>> boxes = new ArrayList<>();
		boxes.add(new ArrayList<>(counts.keySet()));
		while (boxes.size() < COLORS) {
			List<Integer> box = boxes.stream().filter(b -> b.size() > 1).max(Comparator.comparingDouble(
					b -> widest(b)[1] * Math.sqrt(b.stream().mapToLong(counts::get).sum()))).orElse(null);
			if (box == null) {
				break;
			}
			int shift = widest(box)[0];
			box.sort(Comparator.comparingInt(color -> color >> shift & 0xFF));
			long half = box.stream().mapToLong(counts::get).sum() / 2;
			int cut = 0;
			for (long seen = 0; cut < box.size() - 1 && seen < half; cut++) {
				seen += counts.get(box.get(cut));
			}
			cut = Math.max(cut, 1);
			boxes.add(new ArrayList<>(box.subList(cut, box.size())));
			box.subList(cut, box.size()).clear();
		}
		return boxes.stream().mapToInt(box -> average(box, counts)).toArray();
	}

	/** The shift of the channel with the widest range, and that range. */
	private static int[] widest(List<Integer> box) {
		int[] best = {0, -1};
		for (int shift = 0; shift <= 16; shift += 8) {
			int low = 255;
			int high = 0;
			for (int color : box) {
				int value = color >> shift & 0xFF;
				low = Math.min(low, value);
				high = Math.max(high, value);
			}
			if (high - low > best[1]) {
				best = new int[] {shift, high - low};
			}
		}
		return best;
	}

	private static int average(List<Integer> box, Map<Integer, Integer> counts) {
		long all = box.stream().mapToLong(counts::get).sum();
		int color = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			int channel = shift;
			long sum = box.stream().mapToLong(c -> (long) (c >> channel & 0xFF) * counts.get(c)).sum();
			color |= (int) ((sum + all / 2) / all) << shift;
		}
		return color;
	}

	private static int nearest(int[] palette, int color) {
		int best = 0;
		int distance = Integer.MAX_VALUE;
		for (int i = 0; i < palette.length; i++) {
			int d = 0;
			for (int shift = 0; shift <= 16; shift += 8) {
				int step = (palette[i] >> shift & 0xFF) - (color >> shift & 0xFF);
				d += step * step;
			}
			if (d < distance) {
				distance = d;
				best = i;
			}
		}
		return best;
	}

	/** The part of the image that is different, or null when nothing is. */
	private static Rectangle changed(int[] before, int[] now, int width) {
		Rectangle area = null;
		for (int i = 0; i < now.length; i++) {
			if (before[i] != now[i]) {
				Rectangle pixel = new Rectangle(i % width, i / width, 1, 1);
				if (area == null) {
					area = pixel;
				} else {
					area.add(pixel);
				}
			}
		}
		return area;
	}

	private static BufferedImage difference(int[] before, int[] now, int width, Rectangle area, int[] palette) {
		int[] colors = Arrays.copyOf(palette, COLORS + 1);
		IndexColorModel model = new IndexColorModel(8, colors.length, colors, 0, false, SAME, java.awt.image.DataBuffer.TYPE_BYTE);
		BufferedImage image = new BufferedImage(area.width, area.height, BufferedImage.TYPE_BYTE_INDEXED, model);
		WritableRaster raster = image.getRaster();
		for (int y = 0; y < area.height; y++) {
			for (int x = 0; x < area.width; x++) {
				int i = (area.y + y) * width + area.x + x;
				raster.setSample(x, y, 0, before[i] == now[i] ? SAME : now[i]);
			}
		}
		return image;
	}

	private static IIOMetadata metadata(ImageWriter writer, BufferedImage image, Rectangle area, int hundredths) throws IOException {
		IIOMetadata metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), null);
		String format = metadata.getNativeMetadataFormatName();
		IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
		IIOMetadataNode place = child(root, "ImageDescriptor");
		place.setAttribute("imageLeftPosition", Integer.toString(area.x));
		place.setAttribute("imageTopPosition", Integer.toString(area.y));
		IIOMetadataNode control = child(root, "GraphicControlExtension");
		control.setAttribute("disposalMethod", "doNotDispose");
		control.setAttribute("userInputFlag", "FALSE");
		control.setAttribute("transparentColorFlag", "TRUE");
		control.setAttribute("transparentColorIndex", Integer.toString(SAME));
		control.setAttribute("delayTime", Integer.toString(hundredths));
		IIOMetadataNode loop = new IIOMetadataNode("ApplicationExtension");
		loop.setAttribute("applicationID", "NETSCAPE");
		loop.setAttribute("authenticationCode", "2.0");
		loop.setUserObject(new byte[] {1, 0, 0});
		child(root, "ApplicationExtensions").appendChild(loop);
		metadata.setFromTree(format, root);
		return metadata;
	}

	private static IIOMetadataNode child(IIOMetadataNode root, String name) {
		for (int i = 0; i < root.getLength(); i++) {
			if (root.item(i).getNodeName().equals(name)) {
				return (IIOMetadataNode) root.item(i);
			}
		}
		IIOMetadataNode node = new IIOMetadataNode(name);
		root.appendChild(node);
		return node;
	}
}
