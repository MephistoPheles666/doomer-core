import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Draws the "DOOMER EDITION" title subtitle with the block proportions of the game's edition lettering.
 * java tools/DoomerEdition.java DoomerCore/src/main/resources [preview.png]
 */
public class DoomerEdition {
    static final int WIDTH = 640, HEIGHT = 64, TOP = 4, DEPTH = 7, GAP = 7, SPACE = 20;

    // Each glyph: advance width, then face blocks as x0,y0,x1,y1 on a 40 pixel tall face.
    static final Map<Character, int[][]> GLYPHS = Map.of(
        'D', new int[][]{{41}, {0,0,33,9}, {0,0,11,40}, {0,29,33,40}, {30,7,41,32}},
        'O', new int[][]{{43}, {8,0,35,9}, {8,29,35,40}, {0,7,11,32}, {32,7,43,32}},
        'M', new int[][]{{46}, {0,0,11,40}, {35,0,46,40}, {10,7,19,20}, {27,7,36,20}, {18,13,28,27}},
        'E', new int[][]{{40}, {0,0,40,9}, {0,0,11,40}, {0,15,27,24}, {0,29,40,40}},
        'R', new int[][]{{41}, {0,0,11,40}, {0,0,33,9}, {30,7,41,19}, {0,17,33,26}, {21,24,33,32}, {29,29,41,40}},
        'I', new int[][]{{26}, {0,0,26,9}, {8,0,18,40}, {0,29,26,40}},
        'T', new int[][]{{38}, {0,0,38,10}, {14,0,25,40}},
        'N', new int[][]{{44}, {0,0,11,40}, {33,0,44,40}, {10,7,19,19}, {18,14,27,26}, {26,21,34,32}});

    public static void main(String[] args) throws Exception {
        String text = "DOOMER EDITION";
        int total = -GAP;
        for (char c : text.toCharArray()) total += c == ' ' ? SPACE - GAP : GLYPHS.get(c)[0][0] + GAP;
        var face = new Area();
        double x = (WIDTH - total) / 2.0;
        for (char c : text.toCharArray()) {
            if (c == ' ') { x += SPACE - GAP; continue; }
            int[][] glyph = GLYPHS.get(c);
            for (int i = 1; i < glyph.length; i++) {
                int[] r = glyph[i];
                var block = new Path2D.Double();
                corner(block, x + r[0], r[1], true); corner(block, x + r[2], r[1], false);
                corner(block, x + r[2], r[3], false); corner(block, x + r[0], r[3], false);
                block.closePath();
                face.add(new Area(block));
            }
            x += glyph[0][0] + GAP;
        }
        var solid = new Area(face);
        for (int d = 1; d <= DEPTH; d++) solid.add(face.createTransformedArea(AffineTransform.getTranslateInstance(0, d)));

        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(10, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER, 2));
        g.draw(solid);
        g.fill(solid);
        g.setColor(new Color(0x3d3938));
        g.fill(solid);
        g.setColor(new Color(0xd0c5c0));
        g.fill(face);
        g.dispose();
        // One pixel bevels: shaded top edge, lit bottom edge and a soft step into the extrusion.
        for (int px = 0; px < WIDTH; px++) for (int py = 1; py < HEIGHT - 1; py++) {
            boolean here = face.contains(px + .5, py + .5), above = face.contains(px + .5, py - .5);
            if (here && !above) image.setRGB(px, py, 0xffb8aeaa);
            else if (here && !face.contains(px + .5, py + 1.5)) image.setRGB(px, py, 0xffe6deda);
            else if (!here && above) image.setRGB(px, py, 0xff999391);
        }
        ImageIO.write(image, "png", new File(args[0], "assets/doomercore/textures/gui/doomer_edition.png"));
        System.out.println("lettering width " + total);
        if (args.length > 1) {
            var preview = new BufferedImage(WIDTH * 2, HEIGHT * 2, BufferedImage.TYPE_INT_RGB);
            var p = preview.createGraphics();
            p.setColor(new Color(0x26323c));
            p.fillRect(0, 0, preview.getWidth(), preview.getHeight());
            p.drawImage(image, 0, 0, WIDTH * 2, HEIGHT * 2, null);
            p.dispose();
            ImageIO.write(preview, "png", new File(args[1]));
        }
    }

    /** The game's lettering leans away from the centre towards the bottom. */
    static void corner(Path2D path, double x, int y, boolean first) {
        double sheared = x + (x - WIDTH / 2.0) * .018 * y / 40;
        if (first) path.moveTo(sheared, TOP + y); else path.lineTo(sheared, TOP + y);
    }
}
