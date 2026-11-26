import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

/** Tekent het app-icoon: twee panelen op een blauwe achtergrond. Gebruik: java MakeIcon.java uit.png */
public class MakeIcon {
    public static void main(String[] args) throws Exception {
        int s = 1024;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x2f6fd6));
        g.fill(new RoundRectangle2D.Double(100, 100, 824, 824, 180, 180));
        for (int side = 0; side < 2; side++) {
            int x = 190 + side * 340;
            g.setColor(Color.WHITE);
            g.fill(new RoundRectangle2D.Double(x, 220, 304, 584, 36, 36));
            for (int row = 0; row < 8; row++) {
                boolean cursor = side == 0 && row == 2;
                g.setColor(cursor ? new Color(0x2f6fd6) : row % 3 == 1 ? new Color(0xd40000) : new Color(0x9aa4b2));
                g.fill(new RoundRectangle2D.Double(x + 34, 270 + row * 62, cursor ? 236 : 150 + (row * 37) % 80, 26, 12, 12));
            }
        }
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
    }
}
