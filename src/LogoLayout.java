package alastor.monet;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.widget.ImageView;

/** Applies spacing inside the image, never after ImageView computes its matrix. */
public final class LogoLayout {
    private LogoLayout() {}
    public static Drawable apply(ImageView view, Drawable leaf) {
        // This runs during pre-draw on an already laid-out view. setPadding after
        // setImageDrawable can translate the old matrix and clip the bottom/right.
        // Fractional drawable insets work at every density and view size.
        view.setPadding(0,0,0,0);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable inset = new InsetDrawable(leaf.mutate(),0.16f);
        view.setImageDrawable(inset);
        return view.getDrawable();
    }
}
