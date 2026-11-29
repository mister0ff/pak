package alastor.monet;

/** Color math without Android dependencies, also used by the contrast tests. */
public final class Palette {
    private Palette() {}
    public static int mix(int a, int b, float fraction) {
        float t = Math.max(0, Math.min(1, fraction));
        int r = Math.round(((a >> 16) & 255) * (1-t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1-t) + ((b >> 8) & 255) * t);
        int v = Math.round((a & 255) * (1-t) + (b & 255) * t);
        return 0xff000000 | r << 16 | g << 8 | v;
    }
    private static double linear(int c) {
        double s = c / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
    public static double luminance(int c) {
        return 0.2126*linear((c >> 16)&255) + 0.7152*linear((c >> 8)&255) + 0.0722*linear(c&255);
    }
    public static double contrast(int a, int b) {
        double x=luminance(a), y=luminance(b);
        return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05);
    }
    public static int readable(int foreground, int background) {
        if (contrast(foreground, background)>=4.5) return foreground;
        return contrast(0xff000000,background)>contrast(0xffffffff,background) ? 0xff000000 : 0xffffffff;
    }
}
