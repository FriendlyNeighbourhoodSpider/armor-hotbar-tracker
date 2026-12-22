package local.kitwatch;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Small, scale-specific alpha masks. Use the game's renderer for other scripts. */
class Ui {
    enum Icon { HOME, SEARCH, TIMER, CLOSE, LEFT, RIGHT, ARMOR, HELD, STATS, HISTORY, PAUSE, GRID, INFO, PLAYER, OFF, DOT }
    private static final Identifier[] ATLAS=new Identifier[5];
    static {
        for(int i=1;i<ATLAS.length;i++) ATLAS[i]=Identifier.of("kitwatch","textures/ui"+i+".png");
    }
    private int scale=2;
    private TextRenderer vanilla;

    void begin(TextRenderer renderer) {
        vanilla=renderer;
        var window=MinecraftClient.getInstance().getWindow();
        scale=window==null?2:Math.clamp(window.getScaleFactor(),1,4);
    }

    private static int code(char c, boolean bold) { return c-32+(bold?96:0); }
    static boolean supported(String s) {
        for(int i=0;i<s.length();i++) if(s.charAt(i)<32 || s.charAt(i)>126) return false;
        return true;
    }

    int width(String s,boolean bold) {
        if(!supported(s)) return vanilla.getWidth(s);
        int sum=0;
        for(int i=0;i<s.length();i++) sum+=GlyphWidths.ADVANCE[code(s.charAt(i),bold)];
        return (sum+63)/64;
    }

    String fit(String s,int space,boolean bold) {
        if(width(s,bold)<=space) return s;
        int available=space-width("...",bold);
        if(available<0) return "";
        if(!supported(s)) return vanilla.trimToWidth(s,available)+"...";
        int sum=0,i=0;
        while(i<s.length()) {
            sum+=GlyphWidths.ADVANCE[code(s.charAt(i),bold)];
            if(sum>available*64) break;
            i++;
        }
        return s.substring(0,i)+"...";
    }

    // Place glyphs on physical pixel boundaries, even at non-integral advances.
    void text(DrawContext c,String s,int x,int y,int color,boolean bold) {
        if(s.isEmpty()) return;
        if(!supported(s)) {
            c.drawText(vanilla,s,x,y,color,false);
            return;
        }
        var m=c.getMatrices();
        m.pushMatrix();
        try {
            m.scale(1f/scale);
            int advance=0;
            for(int i=0;i<s.length();i++) {
                int glyph=code(s.charAt(i),bold);
                if(s.charAt(i)!=' ') {
                    int left=(x-2)*scale+(advance*scale+32)/64;
                    c.drawTexture(RenderPipelines.GUI_TEXTURED,ATLAS[scale],left,(y-3)*scale,
                        (glyph%16)*16*scale,(glyph/16)*16*scale,14*scale,15*scale,
                        14*scale,15*scale,256*scale,256*scale,color);
                }
                advance+=GlyphWidths.ADVANCE[glyph];
            }
        } finally { m.popMatrix(); }
    }

    private void mask(DrawContext c,int x,int y,int w,int h,int u,int v,int sw,int sh,int color) {
        if(w<=0 || h<=0) return;
        c.drawTexture(RenderPipelines.GUI_TEXTURED,ATLAS[scale],x,y,u*scale,v*scale,w,h,
            sw*scale,sh*scale,256*scale,256*scale,color);
    }

    void icon(DrawContext c,Icon icon,int x,int y,int size,int color) {
        mask(c,x,y,size,size,icon.ordinal()*16,192,16,16,color);
    }

    // Only the flat spans stretch, so corner curvature is independent of panel size.
    void box(DrawContext c,int x,int y,int w,int h,int radius,int color) {
        int r=Math.min(Math.min(w,h)/2,Math.min(radius,7));
        if (r<1) { c.fill(x,y,x+w,y+h,color); return; }
        int u=r*16;
        mask(c,x,y,r,r,u,208,r,r,color);
        mask(c,x+w-r,y,r,r,u+16-r,208,r,r,color);
        mask(c,x,y+h-r,r,r,u,224-r,r,r,color);
        mask(c,x+w-r,y+h-r,r,r,u+16-r,224-r,r,r,color);
        mask(c,x+r,y,w-2*r,h,u+7,215,2,2,color);
        mask(c,x,y+r,r,h-2*r,u+7,215,2,2,color);
        mask(c,x+w-r,y+r,r,h-2*r,u+7,215,2,2,color);
    }
}
