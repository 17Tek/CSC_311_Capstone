package edu.farmingdale.csc_311_capstone.client;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.List;

// Helpers for the pixel-art UI: cutting widgets out of background.png and animating them.
final class PixelUi {

    private PixelUi() { }

    // Where a widget is drawn in background.png. barX is a column of plain bar background
    // on the same rows, used to tell the bar apart from the widget.
    record Box(int x, int y, int w, int h, int barX) { }

    // Bouncy "ease out back": goes slightly past the target, then settles
    static final Interpolator EASE_OUT_BACK = new Interpolator() {
        @Override
        protected double curve(double t) {
            double c1 = 1.70158, c3 = c1 + 1;
            return 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2);
        }
    };


    // Copies a widget out of the art. Bar-coloured pixels touching the edge of the box
    // (the rounded corners) become transparent, so the widget keeps its real shape.
    static Image cutOut(Image art, Box b) {
        PixelReader in = art.getPixelReader();
        WritableImage out = new WritableImage(in, b.x(), b.y(), b.w(), b.h());
        PixelWriter pw = out.getPixelWriter();
        PixelReader outReader = out.getPixelReader();

        boolean[][] seen = new boolean[b.w()][b.h()];
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        for (int x = 0; x < b.w(); x++) { todo.add(new int[]{x, 0}); todo.add(new int[]{x, b.h() - 1}); }
        for (int y = 0; y < b.h(); y++) { todo.add(new int[]{0, y}); todo.add(new int[]{b.w() - 1, y}); }

        // flood fill from the edges through anything that matches the bar colour
        while (!todo.isEmpty()) {
            int[] p = todo.poll();
            int x = p[0], y = p[1];
            if (x < 0 || y < 0 || x >= b.w() || y >= b.h() || seen[x][y]) continue;
            seen[x][y] = true;
            int bar = in.getArgb(b.barX(), b.y() + y);
            if (!similar(outReader.getArgb(x, y), bar)) continue;
            pw.setArgb(x, y, 0x00000000);
            todo.add(new int[]{x + 1, y}); todo.add(new int[]{x - 1, y});
            todo.add(new int[]{x, y + 1}); todo.add(new int[]{x, y - 1});
        }
        return out;
    }

    // A copy of the art with the given widgets painted over in the bar colour,
    // so the animated versions can move around without the originals showing underneath.
    static Image erase(Image art, List<Box> boxes) {
        PixelReader in = art.getPixelReader();
        WritableImage out = new WritableImage(in, (int) art.getWidth(), (int) art.getHeight());
        PixelWriter pw = out.getPixelWriter();
        for (Box b : boxes) {
            for (int y = b.y(); y < b.y() + b.h(); y++) {
                int bar = in.getArgb(b.barX(), y); // the bar is a vertical gradient, same colour across a row
                for (int x = b.x(); x < b.x() + b.w(); x++) pw.setArgb(x, y, bar);
            }
        }
        return out;
    }

    private static boolean similar(int a, int b) {
        int diff = Math.abs(((a >> 16) & 0xff) - ((b >> 16) & 0xff))
                + Math.abs(((a >> 8) & 0xff) - ((b >> 8) & 0xff))
                + Math.abs((a & 0xff) - (b & 0xff));
        return diff <= 12;
    }


    // Turns a button into its pixel-art picture, with hover / press / disabled animations.
    // The returned property makes the button glow while true (used for "camera is on").
    static BooleanProperty pixelButton(Button button, Image art, Color glowColor) {
        return pixelButton(button, new ImageView(art), glowColor);
    }

    // Same, for a button whose picture is any node (e.g. the mic button, which has no art)
    static BooleanProperty pixelButton(Button button, Node view, Color glowColor) {
        button.setGraphic(view);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY); // text stays for screen readers
        button.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        button.setPickOnBounds(true);
        button.setCursor(Cursor.HAND);
        button.setFocusTraversable(false);

        ColorAdjust adjust = new ColorAdjust();
        DropShadow glow = new DropShadow(0, Color.TRANSPARENT);
        glow.setSpread(0.25);
        glow.setInput(adjust);
        view.setEffect(glow);

        BooleanProperty lit = new SimpleBooleanProperty(false);
        Timeline[] running = { null };

        Runnable update = () -> {
            boolean disabled = button.isDisabled();
            boolean pressed = button.isPressed() && button.isHover();
            boolean hover = button.isHover();

            double lift = 0, scale = 1, bright = 0, sat = 0, opacity = 1, glowAlpha = 0, glowRadius = 0;
            Duration time = Duration.millis(140);
            Interpolator ease = Interpolator.EASE_OUT;

            if (disabled) {
                sat = -0.8; bright = -0.05; opacity = 0.45;
                time = Duration.millis(220);
            } else if (pressed) {
                lift = 1; scale = 0.95; bright = -0.12; glowAlpha = 0.35; glowRadius = 8;
                time = Duration.millis(70);
            } else if (hover) {
                lift = -2; bright = 0.08; glowAlpha = 0.7; glowRadius = 14;
                ease = EASE_OUT_BACK; // little bounce when you hover or let go
            }
            // "on" buttons keep glowing, even while hovered or pressed
            if (lit.get() && !disabled) {
                glowAlpha = Math.max(glowAlpha, 0.85);
                glowRadius = Math.max(glowRadius, 16);
                bright = Math.max(bright, 0.04);
            }

            Color target = glowColor.deriveColor(0, 1, 1, glowAlpha);
            if (running[0] != null) running[0].stop();
            running[0] = new Timeline(new KeyFrame(time,
                    new KeyValue(view.translateYProperty(), lift, ease),
                    new KeyValue(view.scaleXProperty(), scale, ease),
                    new KeyValue(view.scaleYProperty(), scale, ease),
                    new KeyValue(adjust.brightnessProperty(), bright, Interpolator.EASE_OUT),
                    new KeyValue(adjust.saturationProperty(), sat, Interpolator.EASE_OUT),
                    new KeyValue(view.opacityProperty(), opacity, Interpolator.EASE_OUT),
                    new KeyValue(glow.colorProperty(), target, Interpolator.EASE_OUT),
                    new KeyValue(glow.radiusProperty(), glowRadius, Interpolator.EASE_OUT)));
            running[0].play();
        };

        for (ObservableValue<Boolean> state :
                List.of(button.hoverProperty(), button.pressedProperty(), button.disabledProperty(), lit)) {
            state.addListener((o, was, now) -> update.run());
        }
        update.run();
        return lit;
    }


    // The field's box glows while you're typing in it, and dims while the field is disabled.
    static void glowOnFocus(ImageView boxArt, javafx.scene.control.TextField field, Color glowColor) {
        DropShadow glow = new DropShadow(0, Color.TRANSPARENT);
        glow.setSpread(0.2);
        boxArt.setEffect(glow);
        Timeline[] running = { null };

        Runnable update = () -> {
            boolean on = field.isFocused() && !field.isDisabled();
            if (running[0] != null) running[0].stop();
            running[0] = new Timeline(new KeyFrame(Duration.millis(160),
                    new KeyValue(glow.colorProperty(), glowColor.deriveColor(0, 1, 1, on ? 0.75 : 0), Interpolator.EASE_OUT),
                    new KeyValue(glow.radiusProperty(), on ? 12 : 0, Interpolator.EASE_OUT),
                    new KeyValue(boxArt.opacityProperty(), field.isDisabled() ? 0.6 : 1, Interpolator.EASE_OUT)));
            running[0].play();
        };
        field.focusedProperty().addListener((o, a, b) -> update.run());
        field.disabledProperty().addListener((o, a, b) -> update.run());
        update.run();
    }


    // Fades a node to the given opacity. Stops any earlier fade on the same node first.
    static void fade(Node node, double to, double millis, Runnable after) {
        Object old = node.getProperties().get("pixelui.fade");
        if (old instanceof Animation a) a.stop();
        FadeTransition f = new FadeTransition(Duration.millis(millis), node);
        f.setToValue(to);
        f.setInterpolator(Interpolator.EASE_BOTH);
        if (after != null) f.setOnFinished(e -> after.run());
        node.getProperties().put("pixelui.fade", f);
        f.play();
    }

    // Quick side-to-side shake, e.g. for a wrong password
    static void shake(Node node) {
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(node.translateXProperty(), 0)),
                new KeyFrame(Duration.millis(50), new KeyValue(node.translateXProperty(), -7)),
                new KeyFrame(Duration.millis(100), new KeyValue(node.translateXProperty(), 6)),
                new KeyFrame(Duration.millis(150), new KeyValue(node.translateXProperty(), -5)),
                new KeyFrame(Duration.millis(200), new KeyValue(node.translateXProperty(), 3)),
                new KeyFrame(Duration.millis(250), new KeyValue(node.translateXProperty(), -1)),
                new KeyFrame(Duration.millis(300), new KeyValue(node.translateXProperty(), 0)));
        t.play();
    }

    // Quick "boing", e.g. the chat bubble when a message arrives while the chat is closed
    static void bounce(Node node) {
        new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(node.scaleXProperty(), 1), new KeyValue(node.scaleYProperty(), 1)),
                new KeyFrame(Duration.millis(110),
                        new KeyValue(node.scaleXProperty(), 1.18, Interpolator.EASE_OUT),
                        new KeyValue(node.scaleYProperty(), 1.18, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(380),
                        new KeyValue(node.scaleXProperty(), 1, EASE_OUT_BACK),
                        new KeyValue(node.scaleYProperty(), 1, EASE_OUT_BACK))).play();
    }

    // New chat lines and similar: fade in while sliding up a few pixels
    static void popIn(Node node) {
        node.setOpacity(0);
        node.setTranslateY(6);
        new Timeline(new KeyFrame(Duration.millis(220),
                new KeyValue(node.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(node.translateYProperty(), 0, Interpolator.EASE_OUT))).play();
    }
}