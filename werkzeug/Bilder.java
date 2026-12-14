import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Zeichnet die Linien-Symbole der Kopfhörer. Aufruf: java Bilder.java <Ordner>
 * Nur schwarze Linien auf durchsichtigem Grund: Die App färbt sie passend zu hell und dunkel.
 */
public class Bilder {
    static final int S = 360;
    static final float LINIE = 14;
    static Graphics2D g;

    public static void main(String[] a) throws Exception {
        File ziel = new File(a[0]);
        paar(ziel, "pro", Bilder::pro);
        paar(ziel, "klassisch", Bilder::klassisch);
        paar(ziel, "knopf", Bilder::knopf);
        bild(ziel, "case", false, Bilder::gehaeuse);
        bild(ziel, "buegel", false, Bilder::buegel);
    }

    static void paar(File ziel, String name, Runnable r) throws Exception {
        bild(ziel, name + "_rechts", false, r);
        bild(ziel, name + "_links", true, r);
    }

    static void bild(File ziel, String name, boolean spiegeln, Runnable r) throws Exception {
        BufferedImage b = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        g = b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (spiegeln) { g.translate(S, 0); g.scale(-1, 1); }
        g.setStroke(new BasicStroke(LINIE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Color.BLACK);
        r.run();
        ImageIO.write(b, "png", new File(ziel, name + ".png"));
    }

    /** Umriss, der alles dahinter verdeckt. */
    static void form(Shape s) {
        Composite c = g.getComposite();
        g.setComposite(AlphaComposite.Clear);
        g.fill(s);
        g.setComposite(c);
        g.draw(s);
    }

    static Shape oval(double x, double y, double rx, double ry, double grad) {
        return AffineTransform.getRotateInstance(Math.toRadians(grad), x, y)
            .createTransformedShape(new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry));
    }

    static Shape kapsel(double x, double y, double b, double h, double grad) {
        double r = Math.min(b, h);
        return AffineTransform.getRotateInstance(Math.toRadians(grad), x, y)
            .createTransformedShape(new RoundRectangle2D.Double(x - b / 2, y - h / 2, b, h, r, r));
    }

    static Shape kasten(double x, double y, double b, double h, double r) {
        return new RoundRectangle2D.Double(x, y, b, h, 2 * r, 2 * r);
    }

    static void pro() {
        form(kasten(186, 140, 54, 200, 22));
        Path2D kopf = new Path2D.Double();
        kopf.moveTo(112, 89);
        kopf.curveTo(130, 50, 172, 20, 216, 20);
        kopf.curveTo(258, 20, 290, 54, 290, 96);
        kopf.curveTo(290, 150, 232, 188, 171, 188);
        kopf.curveTo(172, 160, 142, 108, 112, 89);
        kopf.closePath();
        form(kopf);
        aufsatz(0);
        g.fill(kapsel(224, 88, 52, 23, -30));
    }

    /** Silikonkappe: runde Kuppel am Kopf, die Öffnung sitzt am Rand. */
    static void aufsatz(double tiefer) {
        AffineTransform vorher = g.getTransform();
        g.translate(0, tiefer);
        Path2D kappe = new Path2D.Double();
        kappe.moveTo(112, 89);
        kappe.curveTo(88, 94, 72, 116, 72, 140);
        kappe.curveTo(72, 170, 104, 206, 136, 206);
        kappe.curveTo(152, 206, 166, 201, 171, 188);
        kappe.curveTo(172, 160, 142, 108, 112, 89);
        kappe.closePath();
        form(kappe);
        Shape alt = g.getClip();
        g.clip(kappe);
        g.draw(oval(95, 169, 12, 31, -33));
        g.setClip(alt);
        g.draw(kappe);
        g.setTransform(vorher);
    }

    static void klassisch() {
        form(kasten(196, 110, 58, 228, 26));
        form(oval(190, 112, 104, 80, -18));
        g.fill(oval(118, 140, 15, 30, 24));
        g.fill(kapsel(225, 92, 46, 20, -18));
    }

    static void knopf() {
        form(oval(212, 154, 104, 108, 0));
        aufsatz(50);
        g.fill(kapsel(232, 118, 56, 23, 0));
    }

    static void gehaeuse() {
        g.setStroke(new BasicStroke(17, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        form(kasten(28, 64, 304, 232, 84));
        g.draw(new Line2D.Double(28, 148, 332, 148));
        g.fill(oval(180, 196, 12, 12, 0));
    }

    static void buegel() {
        Path2D p = new Path2D.Double();
        p.moveTo(72, 190);
        p.curveTo(72, -10, 288, -10, 288, 190);
        g.draw(p);
        form(kasten(34, 180, 78, 144, 36));
        form(kasten(248, 180, 78, 144, 36));
    }
}
