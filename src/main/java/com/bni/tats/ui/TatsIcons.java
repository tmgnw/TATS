package com.bni.tats.ui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Unified 14-16px geometric monoline outline icons (uniform 1.5px stroke, rounded caps)
 * matching a Precision macOS Native Developer Utility aesthetic. Zero filled colorful
 * glyphs or emoji; supports an optional 6px surgical status dot.
 */
public final class TatsIcons {

    private TatsIcons() {
    }

    public enum Kind {
        BRAND_MARK,
        SEARCH,
        PLUS,
        FOLDER,
        RECORD,
        STOP,
        PLAY,
        REPORT,
        EXPORT,
        TRASH,
        ARROW_UP,
        ARROW_DOWN,
        ARROW_LEFT,
        SUN,
        MOON,
        WEB,
        API,
        DESKTOP,
        MOBILE,
        EXCEL,
        SEND,
        REFRESH,
        SAVE,
        COPY,
        CHECK,
        ALERT,
        CLOSE,
        LAYERS,
        CODE,
        TERMINAL,
        STATUS_DOT
    }

    public static Icon of(Kind kind, int size) {
        return of(kind, size, null);
    }

    public static Icon of(Kind kind, int size, Color fixedColor) {
        return new MonolineIcon(kind, size, fixedColor);
    }

    /** Tiny 6px circular surgical status dot (crimson for live recording, emerald for pass). */
    public static Icon statusDot(Color color) {
        return new MonolineIcon(Kind.STATUS_DOT, 8, color);
    }

    private static final class MonolineIcon implements Icon {
        private final Kind kind;
        private final int size;
        private final Color fixedColor;

        MonolineIcon(Kind kind, int size, Color fixedColor) {
            this.kind = kind;
            this.size = size;
            this.fixedColor = fixedColor;
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g2.translate(x, y);

                Color color = fixedColor != null ? fixedColor : (c != null ? c.getForeground() : TatsTheme.iconDefault());
                if (c != null && !c.isEnabled() && fixedColor == null) {
                    color = new Color(color.getRed(), color.getGreen(), color.getBlue(), 100);
                }
                g2.setColor(color);
                float s = size;
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

                switch (kind) {
                    case STATUS_DOT -> g2.fill(new Ellipse2D.Float(1f, 1f, s - 2f, s - 2f));
                    case BRAND_MARK -> {
                        // Crisp monochrome geometric frame + T mark
                        g2.draw(new RoundRectangle2D.Float(1f, 1f, s - 2f, s - 2f, s * 0.28f, s * 0.28f));
                        g2.draw(new Line2D.Float(s * 0.28f, s * 0.34f, s * 0.72f, s * 0.34f));
                        g2.draw(new Line2D.Float(s * 0.5f, s * 0.34f, s * 0.5f, s * 0.72f));
                    }
                    case SEARCH -> {
                        g2.draw(new Ellipse2D.Float(s * 0.16f, s * 0.16f, s * 0.52f, s * 0.52f));
                        g2.draw(new Line2D.Float(s * 0.62f, s * 0.62f, s * 0.84f, s * 0.84f));
                    }
                    case PLUS -> {
                        g2.draw(new Line2D.Float(s * 0.5f, s * 0.2f, s * 0.5f, s * 0.8f));
                        g2.draw(new Line2D.Float(s * 0.2f, s * 0.5f, s * 0.8f, s * 0.5f));
                    }
                    case CLOSE -> {
                        g2.draw(new Line2D.Float(s * 0.26f, s * 0.26f, s * 0.74f, s * 0.74f));
                        g2.draw(new Line2D.Float(s * 0.74f, s * 0.26f, s * 0.26f, s * 0.74f));
                    }
                    case FOLDER -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.14f, s * 0.28f);
                        p.lineTo(s * 0.42f, s * 0.28f);
                        p.lineTo(s * 0.52f, s * 0.38f);
                        p.lineTo(s * 0.86f, s * 0.38f);
                        p.lineTo(s * 0.86f, s * 0.78f);
                        p.lineTo(s * 0.14f, s * 0.78f);
                        p.closePath();
                        g2.draw(p);
                    }
                    case RECORD -> {
                        g2.draw(new Ellipse2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.72f));
                        g2.fill(new Ellipse2D.Float(s * 0.34f, s * 0.34f, s * 0.32f, s * 0.32f));
                    }
                    case STOP -> g2.draw(new RoundRectangle2D.Float(s * 0.24f, s * 0.24f, s * 0.52f, s * 0.52f, s * 0.12f, s * 0.12f));
                    case PLAY -> {
                        Path2D tri = new Path2D.Float();
                        tri.moveTo(s * 0.28f, s * 0.18f);
                        tri.lineTo(s * 0.80f, s * 0.50f);
                        tri.lineTo(s * 0.28f, s * 0.82f);
                        tri.closePath();
                        g2.draw(tri);
                    }
                    case REPORT -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.2f, s * 0.12f, s * 0.6f, s * 0.76f, s * 0.1f, s * 0.1f));
                        g2.draw(new Line2D.Float(s * 0.34f, s * 0.38f, s * 0.66f, s * 0.38f));
                        g2.draw(new Line2D.Float(s * 0.34f, s * 0.54f, s * 0.66f, s * 0.54f));
                        g2.draw(new Line2D.Float(s * 0.34f, s * 0.70f, s * 0.54f, s * 0.70f));
                    }
                    case EXPORT -> {
                        g2.draw(new Line2D.Float(s * 0.5f, s * 0.62f, s * 0.5f, s * 0.18f));
                        Path2D head = new Path2D.Float();
                        head.moveTo(s * 0.32f, s * 0.36f);
                        head.lineTo(s * 0.5f, s * 0.18f);
                        head.lineTo(s * 0.68f, s * 0.36f);
                        g2.draw(head);
                        Path2D tray = new Path2D.Float();
                        tray.moveTo(s * 0.18f, s * 0.58f);
                        tray.lineTo(s * 0.18f, s * 0.82f);
                        tray.lineTo(s * 0.82f, s * 0.82f);
                        tray.lineTo(s * 0.82f, s * 0.58f);
                        g2.draw(tray);
                    }
                    case TRASH -> {
                        g2.draw(new Line2D.Float(s * 0.2f, s * 0.28f, s * 0.8f, s * 0.28f));
                        g2.draw(new Line2D.Float(s * 0.38f, s * 0.18f, s * 0.62f, s * 0.18f));
                        Path2D bin = new Path2D.Float();
                        bin.moveTo(s * 0.28f, s * 0.28f);
                        bin.lineTo(s * 0.32f, s * 0.82f);
                        bin.lineTo(s * 0.68f, s * 0.82f);
                        bin.lineTo(s * 0.72f, s * 0.28f);
                        g2.draw(bin);
                    }
                    case ARROW_UP -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.24f, s * 0.62f);
                        p.lineTo(s * 0.5f, s * 0.34f);
                        p.lineTo(s * 0.76f, s * 0.62f);
                        g2.draw(p);
                    }
                    case ARROW_DOWN -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.24f, s * 0.38f);
                        p.lineTo(s * 0.5f, s * 0.66f);
                        p.lineTo(s * 0.76f, s * 0.38f);
                        g2.draw(p);
                    }
                    case ARROW_LEFT -> {
                        g2.draw(new Line2D.Float(s * 0.78f, s * 0.5f, s * 0.24f, s * 0.5f));
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.44f, s * 0.28f);
                        p.lineTo(s * 0.22f, s * 0.5f);
                        p.lineTo(s * 0.44f, s * 0.72f);
                        g2.draw(p);
                    }
                    case SUN -> {
                        g2.draw(new Ellipse2D.Float(s * 0.32f, s * 0.32f, s * 0.36f, s * 0.36f));
                        for (int i = 0; i < 8; i++) {
                            double a = Math.PI * i / 4.0;
                            g2.draw(new Line2D.Float(
                                    (float) (s * 0.5 + Math.cos(a) * s * 0.29),
                                    (float) (s * 0.5 + Math.sin(a) * s * 0.29),
                                    (float) (s * 0.5 + Math.cos(a) * s * 0.41),
                                    (float) (s * 0.5 + Math.sin(a) * s * 0.41)));
                        }
                    }
                    case MOON -> {
                        g2.draw(new Arc2D.Float(s * 0.2f, s * 0.2f, s * 0.6f, s * 0.6f, 45, 250, Arc2D.OPEN));
                        g2.draw(new Arc2D.Float(s * 0.36f, s * 0.16f, s * 0.48f, s * 0.48f, 120, 150, Arc2D.OPEN));
                    }
                    case WEB -> {
                        g2.draw(new Ellipse2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.72f));
                        g2.draw(new Ellipse2D.Float(s * 0.34f, s * 0.14f, s * 0.32f, s * 0.72f));
                        g2.draw(new Line2D.Float(s * 0.16f, s * 0.5f, s * 0.84f, s * 0.5f));
                    }
                    case API, CODE -> {
                        Path2D l = new Path2D.Float();
                        l.moveTo(s * 0.38f, s * 0.24f);
                        l.lineTo(s * 0.18f, s * 0.5f);
                        l.lineTo(s * 0.38f, s * 0.76f);
                        g2.draw(l);
                        Path2D r = new Path2D.Float();
                        r.moveTo(s * 0.62f, s * 0.24f);
                        r.lineTo(s * 0.82f, s * 0.5f);
                        r.lineTo(s * 0.62f, s * 0.76f);
                        g2.draw(r);
                        g2.draw(new Line2D.Float(s * 0.55f, s * 0.26f, s * 0.45f, s * 0.74f));
                    }
                    case DESKTOP -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.14f, s * 0.18f, s * 0.72f, s * 0.48f, s * 0.08f, s * 0.08f));
                        g2.draw(new Line2D.Float(s * 0.5f, s * 0.66f, s * 0.5f, s * 0.82f));
                        g2.draw(new Line2D.Float(s * 0.32f, s * 0.82f, s * 0.68f, s * 0.82f));
                    }
                    case MOBILE -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.26f, s * 0.12f, s * 0.48f, s * 0.76f, s * 0.12f, s * 0.12f));
                        g2.draw(new Line2D.Float(s * 0.44f, s * 0.76f, s * 0.56f, s * 0.76f));
                    }
                    case EXCEL -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.16f, s * 0.16f, s * 0.68f, s * 0.68f, s * 0.1f, s * 0.1f));
                        g2.draw(new Line2D.Float(s * 0.16f, s * 0.4f, s * 0.84f, s * 0.4f));
                        g2.draw(new Line2D.Float(s * 0.44f, s * 0.16f, s * 0.44f, s * 0.84f));
                    }
                    case SEND -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.16f, s * 0.22f);
                        p.lineTo(s * 0.84f, s * 0.5f);
                        p.lineTo(s * 0.16f, s * 0.78f);
                        p.lineTo(s * 0.32f, s * 0.5f);
                        p.closePath();
                        g2.draw(p);
                    }
                    case REFRESH -> {
                        g2.draw(new Arc2D.Float(s * 0.18f, s * 0.18f, s * 0.64f, s * 0.64f, 40, 290, Arc2D.OPEN));
                        Path2D tip = new Path2D.Float();
                        tip.moveTo(s * 0.64f, s * 0.16f);
                        tip.lineTo(s * 0.82f, s * 0.28f);
                        tip.lineTo(s * 0.64f, s * 0.38f);
                        g2.draw(tip);
                    }
                    case SAVE -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.16f, s * 0.16f, s * 0.68f, s * 0.68f, s * 0.1f, s * 0.1f));
                        g2.draw(new RoundRectangle2D.Float(s * 0.3f, s * 0.16f, s * 0.36f, s * 0.24f, s * 0.04f, s * 0.04f));
                        g2.draw(new Line2D.Float(s * 0.3f, s * 0.64f, s * 0.7f, s * 0.64f));
                    }
                    case COPY -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.34f, s * 0.3f, s * 0.5f, s * 0.54f, s * 0.08f, s * 0.08f));
                        Path2D back = new Path2D.Float();
                        back.moveTo(s * 0.62f, s * 0.3f);
                        back.lineTo(s * 0.62f, s * 0.18f);
                        back.lineTo(s * 0.18f, s * 0.18f);
                        back.lineTo(s * 0.18f, s * 0.68f);
                        back.lineTo(s * 0.34f, s * 0.68f);
                        g2.draw(back);
                    }
                    case CHECK -> {
                        Path2D p = new Path2D.Float();
                        p.moveTo(s * 0.2f, s * 0.54f);
                        p.lineTo(s * 0.42f, s * 0.74f);
                        p.lineTo(s * 0.82f, s * 0.28f);
                        g2.draw(p);
                    }
                    case ALERT -> {
                        g2.draw(new Ellipse2D.Float(s * 0.14f, s * 0.14f, s * 0.72f, s * 0.72f));
                        g2.draw(new Line2D.Float(s * 0.5f, s * 0.32f, s * 0.5f, s * 0.54f));
                        g2.fill(new Ellipse2D.Float(s * 0.45f, s * 0.65f, s * 0.1f, s * 0.1f));
                    }
                    case LAYERS -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.16f, s * 0.2f, s * 0.68f, s * 0.18f, s * 0.06f, s * 0.06f));
                        g2.draw(new RoundRectangle2D.Float(s * 0.16f, s * 0.54f, s * 0.68f, s * 0.26f, s * 0.06f, s * 0.06f));
                    }
                    case TERMINAL -> {
                        g2.draw(new RoundRectangle2D.Float(s * 0.14f, s * 0.18f, s * 0.72f, s * 0.64f, s * 0.1f, s * 0.1f));
                        Path2D chev = new Path2D.Float();
                        chev.moveTo(s * 0.28f, s * 0.38f);
                        chev.lineTo(s * 0.42f, s * 0.5f);
                        chev.lineTo(s * 0.28f, s * 0.62f);
                        g2.draw(chev);
                        g2.draw(new Line2D.Float(s * 0.48f, s * 0.62f, s * 0.68f, s * 0.62f));
                    }
                }
            } finally {
                g2.dispose();
            }
        }
    }
}
