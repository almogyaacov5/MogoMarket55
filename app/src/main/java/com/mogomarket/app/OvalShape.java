package com.mogomarket.app;

import android.graphics.RectF;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.shape.CornerSize;
import com.google.android.material.shape.CornerTreatment;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.shape.ShapePath;

/** Turns a button into a true ellipse, keeping its colours, frame and ripple. */
final class OvalShape {
    private OvalShape() {}

    static void apply(MaterialButton button) {
        if (button == null) return;
        button.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                .setTopLeftCorner(new Quarter(false))
                .setTopRightCorner(new Quarter(true))
                .setBottomRightCorner(new Quarter(false))
                .setBottomLeftCorner(new Quarter(true))
                .build());
    }

    /** A quarter of the ellipse that fills the button. */
    private static final class Quarter extends CornerTreatment {
        /** At two of the corners the path's own axes are turned a quarter turn. */
        private final boolean turned;

        Quarter(boolean turned) {
            this.turned = turned;
        }

        @Override
        public void getCornerPath(@NonNull ShapePath path, float angle, float interpolation,
                                  @NonNull RectF bounds, @NonNull CornerSize size) {
            float x = (turned ? bounds.height() : bounds.width()) / 2f * interpolation;
            float y = (turned ? bounds.width() : bounds.height()) / 2f * interpolation;
            path.reset(0, y, 180, 180 - angle);
            path.addArc(0, 0, 2 * x, 2 * y, 180, angle);
        }
    }
}
