package alastor.monet;

import android.content.res.ColorStateList;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.widget.ImageView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(manifest=Config.NONE,sdk={28,35})
public class LogoLayoutTest {
    private Drawable leaf() {
        ShapeDrawable leaf=new ShapeDrawable();
        leaf.setIntrinsicWidth(640);leaf.setIntrinsicHeight(640);
        return leaf;
    }
    private ImageView laidOutView(int size) {
        ImageView v=new ImageView(RuntimeEnvironment.getApplication());
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImageDrawable(leaf());
        v.layout(0,0,size,size);
        return v;
    }
    private RectF contentRect(ImageView v) {
        Drawable image=v.getDrawable();
        Drawable content=image instanceof InsetDrawable?((InsetDrawable)image).getDrawable():image;
        RectF r=new RectF(content.getBounds());
        v.getImageMatrix().mapRect(r);
        r.offset(v.getPaddingLeft(),v.getPaddingTop());
        return r;
    }
    private void centeredAndInset(ImageView v) {
        RectF r=contentRect(v);
        assertTrue("Icon needs left space: "+r,r.left>=v.getWidth()*0.15f);
        assertTrue("Icon needs top space: "+r,r.top>=v.getHeight()*0.15f);
        assertTrue("Icon overflow right: "+r,r.right<=v.getWidth()*0.85f);
        assertTrue("Icon overflow bottom: "+r,r.bottom<=v.getHeight()*0.85f);
        assertEquals(v.getWidth()/2f,r.centerX(),1f);
        assertEquals(v.getHeight()/2f,r.centerY(),1f);
    }
    @Test public void reproducesOldBottomRightOverflow() {
        ImageView v=laidOutView(93);
        v.setImageDrawable(leaf());
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setPadding(15,15,15,15);
        RectF old=contentRect(v);
        assertTrue("Old order should reproduce clipping: "+old,old.right>v.getWidth()&&old.bottom>v.getHeight());
    }
    @Test public void fixCentersImmediatelyWithoutAnotherLayoutPass() {
        for(int size:new int[]{38,76,93,114,152}) {
            ImageView v=laidOutView(size);
            v.setPadding(size/6,size/6,size/6,size/6);
            LogoLayout.apply(v,leaf());
            centeredAndInset(v);
        }
    }
    @Test public void tintBackgroundAndResizeKeepLogoInsideTile() {
        ImageView v=laidOutView(93);
        LogoLayout.apply(v,leaf());
        v.setImageTintList(ColorStateList.valueOf(0xffe8def8));
        GradientDrawable tile=new GradientDrawable();tile.setColor(0xff4a4458);tile.setCornerRadius(30);
        v.setBackground(tile);
        centeredAndInset(v);
        v.layout(0,0,76,76);
        centeredAndInset(v);
        v.setImageTintList(ColorStateList.valueOf(0xff1d192b));
        centeredAndInset(v);
    }
}
