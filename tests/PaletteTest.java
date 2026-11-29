import alastor.monet.Palette;
public final class PaletteTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public static void main(String[] args){
        check(Math.abs(Palette.contrast(0xff000000,0xffffffff)-21)<1e-8,"Black/white WCAG ratio");
        check(Palette.mix(0xff000000,0xffffffff,0.5f)==0xff808080,"Channel rounding");
        check(Palette.mix(0xff000000,0xffffffff,-1)==0xff000000,"Lower clamp");
        check(Palette.mix(0xff000000,0xffffffff,2)==0xffffffff,"Upper clamp");
        java.util.Random r=new java.util.Random(5287);
        for(int i=0;i<20000;i++){
            int fg=r.nextInt()|0xff000000,bg=r.nextInt()|0xff000000;
            check(Palette.contrast(Palette.readable(fg,bg),bg)>=4.5,"Readable fallback pair "+i);
        }
        System.out.println("Palette: reference ratios, clamping and 20,000 contrast cases passed");
    }
}
