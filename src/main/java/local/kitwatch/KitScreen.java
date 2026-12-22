package local.kitwatch;

import java.util.*;
import local.kitwatch.Ui.Icon;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

/** An in-world, non-pausing two-pane browser. All positions are in scaled GUI pixels. */
final class KitScreen extends Screen {
    private static final String TITLE="Armor & Hotbar Tracker";
    private static final int PAPER=0xFFFAF9FC, MUTED=0xFFA7A2B0, DIM=0xFF88828F,
        BLUE=0xFF176FFF, HOVER_BLUE=0xFF267AFE, PALE=0xFFDAE8FF, SKY=0xFF80B2FF,
        GOLD=0xFFF0C78C, INK=0xFF131114, ROW=0xFF1C191F, HOT=0xFF28242D,
        WELL=0xFF211E25, CHIP=0xFF29252E, CONTROL=0xFF1B181D;
    private final Ui ui=new Ui();
    private final TextFieldWidget search;
    private String query="";
    private static final String[] TABS = {"Armor","Held items","Statistics"};
    private static final Icon[] TAB_ICONS = {Icon.ARMOR,Icon.HELD,Icon.STATS};
    private final Map<Supply,ItemStack> icons = new EnumMap<>(Supply.class);
    private final List<PlayerLog> players = new ArrayList<>();
    private final List<Target> targets = new ArrayList<>();
    private record Target(int x,int y,int w,int h,Runnable action) {
        boolean inside(double px,double py) { return px>=x && px<x+w && py>=y && py<y+h; }
    }

    private UUID selected;
    private boolean away, showHistory, revealSelection;
    private int tab, first, offset, maxFirst, maxOffset;
    private int x,y,w,h,pad,split,dx,dw,end,top,bottom,mx,my;
    private long now;
    private List<Text> tooltip;

    KitScreen() {
        super(Text.literal(TITLE));
        search=new SearchField();
        search.setMaxLength(48);
        search.setDrawsBackground(false);
        search.setTextShadow(false);
        search.setEditableColor(PAPER);
        search.setVisible(KitWatch.enabled());
        search.setChangedListener(value -> {
            String next=value.strip().toLowerCase(Locale.ROOT);
            if(!next.equals(query)) {
                query=next;
                revealSelection=true;
                first=offset=0;
            }
        });
        for (Supply type : Supply.values()) icons.put(type,type.icon());
    }
    @Override protected void init() {
        addSelectableChild(search);
    }
    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext c,int mouseX,int mouseY,float delta) {
        c.fill(0,0,width,height,0x99050910);
    }

    private void label(DrawContext c,String text,int a,int b,int color) {
        ui.text(c,text,a,b,color,false);
    }
    private void strong(DrawContext c,String text,int a,int b,int color) {
        ui.text(c,text,a,b,color,true);
    }
    private void center(DrawContext c,String text,int a,int b,int color) {
        strong(c,text,a-ui.width(text,true)/2,b,color);
    }
    private boolean hit(int a,int b,int width,int height) {
        return mx>=a && mx<a+width && my>=b && my<b+height;
    }
    private void tip(String... lines) {
        tooltip=new ArrayList<>();
        for(String line:lines) tooltip.add(Text.literal(line));
    }
    private void target(int a,int b,int width,int height,Runnable action) {
        if(action!=null) targets.add(new Target(a,b,width,height,action));
    }
    private void button(DrawContext c,Icon icon,String text,int a,int b,int width,int height,
                        boolean primary,Runnable action) {
        boolean hot=action!=null && hit(a,b,width,height);
        int color=action==null?DIM:primary || hot?PAPER:MUTED;
        ui.box(c,a,b,width,height,4,primary?(hot?HOVER_BLUE:BLUE):hot?HOT:CONTROL);
        int mid=b+height/2;
        String title=ui.fit(text,width-(icon==null?6:20),true);
        int left=a+(width-ui.width(title,true)-(icon==null?0:title.isEmpty()?10:14))/2;
        if(icon!=null) ui.icon(c,icon,left,mid-5,10,color);
        if(!title.isEmpty()) strong(c,title,left+(icon==null?0:14),mid-4,color);
        target(a,b,width,height,action);
    }

    private void tabButton(DrawContext c,Icon icon,String text,int a,int width,boolean chosen,Runnable action) {
        int b=top+29;
        boolean hot=hit(a,b,width,19);
        int color=chosen?PAPER:hot?PALE:MUTED;
        int pad=width>=86?6:3;
        boolean withIcon=icon!=null && width>ui.width(text,true)+14+pad*2;
        int left=a+pad;
        if(withIcon) {
            ui.icon(c,icon,left,b+3,11,chosen?SKY:color);
            left+=14;
        }
        strong(c,ui.fit(text,width-(left-a)-1,true),left,b+5,color);
        if(chosen) ui.box(c,a+pad,b+17,10,2,1,BLUE);
        target(a,b,width,19,action);
    }

    private void header(DrawContext c) {
        boolean on=KitWatch.enabled();
        int a=x+pad,b=y+6;
        ui.box(c,a,b,ui.width(TITLE,true)+30,20,4,CONTROL);
        ui.icon(c,Icon.HOME,a+7,b+5,10,PAPER);
        strong(c,TITLE,a+22,b+6,PAPER);
        if (on) {
            int tw=dw>240?90:49;
            String timer=(dw>240?"Reset after ":"")+KitWatch.roster.minutes+"m";
            button(c,Icon.TIMER,timer,end-83-tw,b,tw,20,false,KitWatch::cycle);
            if (hit(end-83-tw,b,tw,20)) tip("Clear player history after", "1, 5 or 10 minutes away.");
        }
        int left=end-79;
        boolean hot=hit(left,b,54,20);
        ui.box(c,left,b,54,20,4,hot?HOT:CONTROL);
        strong(c,on?"On":"Off",left+7,b+6,on?PAPER:MUTED);
        ui.box(c,left+26,b+4,22,12,6,on?BLUE:0xFF47424C);
        ui.icon(c,Icon.DOT,left+(on?37:28),b+6,8,on?PAPER:0xFFC6C1CC);
        target(left,b,54,20,this::toggle);
        if(hot) {
            if(on) tip("Turn off "+TITLE, "Clears all tracked players and items.");
            else tip("Turn on "+TITLE);
        }
        button(c,Icon.CLOSE,"",end-20,b,20,20,false,this::close);
        if(hit(end-20,b,20,20)) tip("Close (Esc)");
    }

    private void toggle() {
        KitWatch.toggle();
        setFocused(null);
        search.setText("");
        search.setVisible(KitWatch.enabled());
        players.clear();
        targets.clear();
        tooltip=null;
        selected=null;
        first=offset=maxFirst=maxOffset=0;
        away=showHistory=revealSelection=false;
    }

    // Use vanilla editing and clipboard handling. Keep the visible caret and the hit test
    // on the same glyph advances. Other scripts retain the native editor and shaping.
    private final class SearchField extends TextFieldWidget {
        private int anchor, firstChar;
        private long blink;
        SearchField() { super(KitScreen.this.textRenderer,80,10,Text.literal("Search players")); }

        @Override public void setSelectionEnd(int position) {
            super.setSelectionEnd(position);
            anchor=Math.clamp(position,0,getText().length());
        }
        @Override public void setSelectionStart(int position) {
            super.setSelectionStart(position);
            blink=Util.getMeasuringTimeMs();
        }
        private int pos(int i) {
            if(i<=firstChar) return 0;
            return ui.width(getText().substring(firstChar,i),false);
        }
        private int indexAt(double x) {
            int i=Math.min(getText().length(),firstChar);
            int prev=0;
            while(i<getText().length()) {
                int next=pos(i+1);
                if((prev+next)*0.5>x-getX()) break;
                prev=next;
                i++;
            }
            return i;
        }
        @Override public void onClick(Click click,boolean twice) {
            if(!Ui.supported(getText())) { super.onClick(click,twice); return; }
            if(twice) { setCursorToEnd(false); setSelectionEnd(0); }
            else setCursor(indexAt(click.x()),click.hasShift());
        }
        @Override protected void onDrag(Click click,double x,double y) {
            if(Ui.supported(getText())) setCursor(indexAt(click.x()),true);
            else super.onDrag(click,x,y);
        }
        @Override public void renderWidget(DrawContext c,int mouseX,int mouseY,float delta) {
            String s=getText();
            if(!Ui.supported(s)) {
                firstChar=0;
                super.renderWidget(c,mouseX,mouseY,delta);
                return;
            }
            int cursor=getCursor(), w=getWidth()-1;
            firstChar=Math.min(firstChar,cursor);
            while(firstChar<cursor && pos(cursor)>w) firstChar++;
            while(firstChar>0 && ui.width(s.substring(firstChar-1),false)<=w) firstChar--;
            int last=cursor;
            while(last<s.length() && pos(last+1)<=w) last++;
            int caret=getX()+pos(cursor);
            int end=getX()+pos(Math.min(last,anchor));
            if(caret!=end) c.fill(Math.min(caret,end),getY()-1,Math.max(caret,end),getY()+10,BLUE);
            label(c,s.substring(firstChar,last),getX(),getY(),PAPER);
            if((now-blink)/500%2==0) c.fill(caret,getY()-1,caret+1,getY()+9,PAPER);
        }
    }

    private void searchBar(DrawContext c,int a,int width,float delta) {
        int b=top+5;
        int fieldWidth=width-36;
        if (search.getWidth()!=fieldWidth) {
            search.setWidth(fieldWidth);
            revealSelection=true;
            search.setCursor(search.getCursor(),false);
        }
        search.setX(a+19);
        search.setY(b+6);
        boolean focused=search.isFocused();
        if(focused) ui.box(c,a-1,b-1,width+2,22,5,BLUE);
        ui.box(c,a,b,width,20,4,hit(a,b,width,20)?HOT:WELL);
        ui.icon(c,Icon.SEARCH,a+5,b+5,10,focused?SKY:MUTED);
        if(search.getText().isEmpty()) {
            if(!focused) label(c,width>=110?"Search players":"Search",a+19,b+6,MUTED);
        } else {
            ui.icon(c,Icon.CLOSE,a+width-14,b+5,10,hit(a+width-17,b,17,20)?PAPER:MUTED);
        }
        if(focused) search.renderWidget(c,mx,my,delta);
        else if(!search.getText().isEmpty()) label(c,ui.fit(search.getText(),fieldWidth,false),a+19,b+6,PAPER);
    }

    private static String time(long millis) {
        long seconds=Math.max(0,millis/1000);
        return seconds<60 ? seconds+"s" : seconds/60+"m "+seconds%60+"s";
    }
    private static String slot(EquipmentSlot slot) {
        return switch(slot) {
            case HEAD -> "Head";
            case CHEST -> "Chest";
            case LEGS -> "Legs";
            case FEET -> "Feet";
            case OFFHAND -> "Offhand";
            default -> "Main hand";
        };
    }
    private void select(UUID id) {
        if (!Objects.equals(selected,id)) {
            selected=id;
            showHistory=false;
            offset=0;
        }
    }
    private void group(boolean recent) {
        if (away!=recent) { away=recent; select(null); first=0; }
    }
    private void section(int page) { tab=page; offset=0; showHistory=false; }

    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta) {
        mx=mouseX; my=mouseY; now=Util.getMeasuringTimeMs();
        targets.clear(); tooltip=null;
        ui.begin(textRenderer);
        w=Math.min(570,width-12); h=Math.min(342,height-12);
        x=(width-w)/2; y=(height-h)/2;
        pad=w>=400?12:6;
        split=x+Math.clamp(w/3,108,158);
        dx=split+pad; end=x+w-pad; dw=end-dx;
        top=y+32; bottom=y+h-24;
        ui.box(c,x,y+2,w,h,7,0x77000000);
        ui.box(c,x,y,w,h,7,INK);
        header(c);
        if (!KitWatch.enabled()) {
            int mid=x+w/2;
            ui.box(c,mid-15,y+h/2-48,30,30,7,WELL);
            ui.icon(c,Icon.PAUSE,mid-8,y+h/2-41,16,MUTED);
            center(c,"Tracking is off",mid,y+h/2-9,PAPER);
            center(c,"Player history has been cleared.",mid,y+h/2+6,MUTED);
            String enable="Enable "+TITLE;
            int buttonWidth=ui.width(enable,true)+22;
            button(c,null,enable,mid-buttonWidth/2,y+h/2+25,buttonWidth,20,true,this::toggle);
        } else {
            PlayerLog player=sidebar(c,delta);
            if (player==null) {
                maxOffset=offset=0;
                String empty=!query.isEmpty()?"No matches":away?"No recent players":"No players nearby";
                ui.icon(c,query.isEmpty()?Icon.PLAYER:Icon.SEARCH,dx+dw/2-8,(top+bottom)/2-19,16,DIM);
                center(c,empty,dx+dw/2,(top+bottom)/2+4,MUTED);
            } else {
                details(c,player);
                if (maxOffset>0) {
                    pageControls(c,end-66,bottom+1,66,(offset+1)+"/"+(maxOffset+1),
                        offset>0?()->offset--:null,offset<maxOffset?()->offset++:null);
                }
            }
        }
        if (KitWatch.saveError) label(c,"Save failed",dx+2,bottom+6,GOLD);
        if(tooltip!=null) c.drawTooltip(textRenderer,tooltip,mx,my);
    }

    private void pageControls(DrawContext c,int a,int b,int width,String range,Runnable prev,Runnable next) {
        button(c,Icon.LEFT,"",a,b,17,17,false,prev);
        button(c,Icon.RIGHT,"",a+width-17,b,17,17,false,next);
        center(c,ui.fit(range,width-36,true),a+width/2,b+5,MUTED);
    }

    private PlayerLog sidebar(DrawContext c,float delta) {
        int near=0, recent=0;
        players.clear();
        PlayerLog active=null;
        for(PlayerLog p:KitWatch.roster.logs.values()) {
            // A frame can cross the timeout before the next tick removes the log.
            if(KitWatch.roster.expired(p,now) || p.match(query)==null) continue;
            if(p.nearby) near++; else recent++;
            if(p.nearby==away) continue;
            players.add(p);
            if(p.id.equals(selected)) active=p;
        }
        players.sort(Comparator.comparing(p->p.name,String.CASE_INSENSITIVE_ORDER));
        int a=x+pad, width=split-a-5, half=width/2;
        searchBar(c,a,width,delta);
        tabButton(c,null,"Near "+near,a,half,!away,()->group(false));
        tabButton(c,null,"Away "+recent,a+half,width-half,away,()->group(true));
        int pitch=Math.clamp((bottom-top-54)/8,27,34);
        int n=Math.max(1,(bottom-top-54)/pitch);
        maxFirst=Math.max(0,players.size()-n);
        first=Math.clamp(first,0,maxFirst);
        if (active==null) {
            active=players.isEmpty()?null:players.get(first);
            select(active==null?null:active.id);
        }
        // Keep the result visible when clearing or broadening a search.
        if (revealSelection) {
            if (active!=null) {
                int index=players.indexOf(active);
                if(index>=first+n || index<first) first=Math.clamp(index-n/2,0,maxFirst);
            }
            revealSelection=false;
        }
        for (int i=0;i<n && first+i<players.size();i++) {
            PlayerLog p=players.get(first+i);
            int b=top+54+i*pitch;
            int height=pitch-3;
            boolean chosen=selected.equals(p.id), hot=hit(a,b,width,height);
            int mid=b+height/2;
            if(chosen || hot) ui.box(c,a,b,width,height,4,chosen?BLUE:HOT);
            int face=height>=25?16:14;
            PlayerSkinDrawer.draw(c,p.skin,a+6,mid-face/2,face);
            String name=p.match(query);
            String info=away?time(now-p.lastSeen)+" ago":Math.round(p.distance)+" blocks";
            int textX=a+face+11;
            strong(c,ui.fit(name,width-face-15,true),textX,mid-9,chosen||hot?PAPER:0xFFCCC8D2);
            label(c,ui.fit(info,width-face-15,false),textX,mid+1,chosen?PALE:DIM);
            if(hot && !name.equals(p.name)) tip(name,p.name);
            else if(hot && ui.width(name,true)>width-face-15) tip(name);
            target(a,b,width,height,()->select(p.id));
        }
        if(maxFirst>0) {
            pageControls(c,a,bottom+1,width,(first+1)+"-"+Math.min(first+n,players.size()),
                first>0?()->first=Math.max(0,first-n):null,
                first<maxFirst?()->first=Math.min(maxFirst,first+n):null);
            scrollMark(c,a+width+3,top+54,n*pitch-3,first,n,players.size());
        }
        return active;
    }

    private void scrollMark(DrawContext c,int a,int b,int span,int first,int visible,int total) {
        if(total<=visible) return;
        int thumb=Math.max(8,span*visible/total);
        ui.box(c,a,b,2,span,1,WELL);
        ui.box(c,a,b+(span-thumb)*first/(total-visible),2,thumb,1,0xFF534D59);
    }

    private void details(DrawContext c,PlayerLog p) {
        int a=dx+4;
        PlayerSkinDrawer.draw(c,p.skin,a,top+6,18);
        String alias=p.match(query);
        String title=p.name.equals(alias)?p.name:p.name+"  ("+alias+")";
        strong(c,ui.fit(title,dw-28,true),a+24,top+5,PAPER);
        if(hit(dx,top,dw,25) && ui.width(title,true)>dw-28) tip(title);
        String state=p.nearby?Math.round(p.distance)+" blocks away":
            "Clears in "+time(p.lastSeen+KitWatch.roster.timeout()-now);
        label(c,ui.fit(state,dw-28,false),a+24,top+16,p.nearby?DIM:GOLD);
        for(int i=0;i<3;i++) {
            int k=i;
            int firstWidth=(dw-24)/3, secondWidth=(dw-firstWidth)/2;
            int left=dx+(i==0?0:i==1?firstWidth:firstWidth+secondWidth);
            int size=i==0?firstWidth:i==1?secondWidth:end-left;
            tabButton(c,TAB_ICONS[i],TABS[i],left,size,i==tab,()->section(k));
        }
        int start=top+54;
        if(tab==2) statistics(c,p,start);
        else if(tab==1) {
            strong(c,showHistory?"Item history":"Observed hotbar",dx+4,start+5,MUTED);
            button(c,showHistory?Icon.GRID:Icon.HISTORY,showHistory?"Hotbar":"History",end-62,start,62,18,false,()->{
                showHistory=!showHistory;
                offset=0;
            });
            if(showHistory) gear(c,p,start+22);
            else hotbar(c,p,start+22);
        } else gear(c,p,start);
    }
    private void hotbar(DrawContext c, PlayerLog p, int start) {
        maxOffset=offset=0;
        int available=bottom-start;
        int gap=dw>=245?4:2;
        int slot=(dw-gap*8)/9;
        int left=dx+(dw-slot*9-gap*8)/2;
        int tall=Math.min(slot+3,Math.max(18,available-61));
        int barTop=start+Math.clamp((available-tall-56)/4,3,14);
        int infoTop=barTop+tall+Math.clamp((available-tall)/4,16,24);
        boolean live=p.nearby && p.selectedSlot>=0;
        for(int i=0;i<p.hotbar.length;i++) {
            int a=left+i*(slot+gap);
            boolean active=live && p.selectedSlot==i;
            boolean hot=hit(a,barTop,slot,tall);
            PlayerLog.Entry entry=p.hotbar[i];
            ui.box(c,a,barTop,slot,tall,Math.min(5,slot/5),active?BLUE:hot?HOT:ROW);
            if(entry!=null) {
                int size=Math.min(Math.min(slot-2,tall-2),28);
                var m=c.getMatrices();
                m.pushMatrix();
                try {
                    m.translate(a+(slot-size)/2,barTop+(tall-size)/2);
                    m.scale(size/16f);
                    stackIcon(c,entry.stack(),0,0,false);
                } finally { m.popMatrix(); }
                int count=entry.stack().getCount();
                if(count>1) {
                    String qty=Integer.toString(count);
                    int badge=ui.width(qty,true)+4;
                    ui.box(c,a+slot-badge,barTop+tall-11,badge,11,3,0xED100F13);
                    strong(c,qty,a+slot-badge+2,barTop+tall-10,PAPER);
                }
            }
            center(c,Integer.toString(i+1),a+slot/2,barTop+tall+4,
                active?SKY:hot?PAPER:entry==null?0xFF645F6A:MUTED);
            if(hot) {
                if(entry==null) tip("No item seen here yet");
                else stackTip(entry.stack(),active?"In main hand":
                    "Last seen "+time(now-(p.selectedSlot==i?p.lastSeen:entry.when()))+" ago");
            }
        }
        int remaining=bottom-infoTop;
        if(remaining<25) {
            ItemStack off=p.current.getOrDefault(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            if (remaining>=16) {
                label(c,"Offhand",dx+2,infoTop+4,MUTED);
                if (!off.isEmpty()) {
                    stackIcon(c,off,dx+50,infoTop,true);
                    if(hit(dx+50,infoTop,17,17)) stackTip(off,"Offhand");
                } else label(c,"Empty",dx+50,infoTop+4,MUTED);
            }
            return;
        }
        if(dw<228 && remaining>=49) {
            int height=Math.min(29,(remaining-3)/2);
            hand(c,p,EquipmentSlot.MAINHAND,dx,infoTop,dw,height);
            hand(c,p,EquipmentSlot.OFFHAND,dx,infoTop+height+3,dw,height);
            return;
        }
        int half=(dw-6)/2, height=Math.min(36,remaining);
        hand(c,p,EquipmentSlot.MAINHAND,dx,infoTop,half,height);
        hand(c,p,EquipmentSlot.OFFHAND,dx+half+6,infoTop,dw-half-6,height);
        if(remaining>=height+24) {
            ui.icon(c,Icon.INFO,dx+3,infoTop+height+10,10,DIM);
            label(c,ui.fit("Slots fill in the order items were seen.",dw-21,false),
                dx+17,infoTop+height+11,DIM);
        }
    }

    private void hand(DrawContext c,PlayerLog p,EquipmentSlot slot,int a,int b,int width,int h) {
        ItemStack stack=p.current.getOrDefault(slot,ItemStack.EMPTY);
        boolean hot=hit(a,b,width,h);
        int mid=b+h/2;
        ui.box(c,a,b,width,h,5,hot?HOT:ROW);
        if(stack.isEmpty()) ui.icon(c,Icon.OFF,a+8,mid-6,12,DIM);
        else stackIcon(c,stack,a+6,mid-8,true);
        label(c,slot(slot),a+27,mid-9,MUTED);
        strong(c,ui.fit(stack.isEmpty()?"Empty":stack.getName().getString(),width-30,true),a+27,mid+1,PAPER);
        if(hot) stackTip(stack,slot(slot)+(p.nearby?"":" / last seen"));
    }

    // Vanilla drawStackOverlay includes the local player's cooldown. Only draw
    // durability and the observed count so local cooldowns never appear on other players.
    private void stackIcon(DrawContext c, ItemStack stack,int a,int b,boolean countVisible) {
        c.drawItemWithoutEntity(stack,a,b);
        if(stack.isItemBarVisible()) {
            c.fill(a+2,b+13,a+15,b+15,0xFF000000);
            c.fill(a+2,b+13,a+2+stack.getItemBarStep(),b+14,0xFF000000|stack.getItemBarColor());
        }
        if(countVisible && stack.getCount()>1) {
            String count=Integer.toString(stack.getCount());
            int left=a+17-ui.width(count,true);
            ui.box(c,left-1,b+8,a+19-left,10,2,0xED100F13);
            strong(c,count,left,b+9,PAPER);
        }
    }

    static List<String> enchantments(ItemStack stack) {
        List<String> names=new ArrayList<>();
        for(var e:stack.getEnchantments().getEnchantmentEntries())
            names.add(e.getKey().value().description().getString()+" "+e.getIntValue());
        return names;
    }

    private void stackTip(ItemStack stack,String note) {
        if(stack.isEmpty()) return;
        tooltip=new ArrayList<>();
        tooltip.add(Text.literal(stack.getName().getString()+"  x"+stack.getCount()).withColor(SKY & 0xFFFFFF));
        for(String enchant:enchantments(stack)) tooltip.add(Text.literal(enchant).withColor(PALE & 0xFFFFFF));
        if(stack.isDamageable()) tooltip.add(Text.literal("Durability "+(stack.getMaxDamage()-stack.getDamage())+"/"+stack.getMaxDamage()));
        var potion=stack.get(net.minecraft.component.DataComponentTypes.POTION_CONTENTS);
        if(potion!=null) for(var effect:potion.getEffects()) {
            var name=net.minecraft.component.type.PotionContentsComponent.getEffectText(effect.getEffectType(),effect.getAmplifier());
            tooltip.add(Text.literal(name.getString()+(effect.getDuration()>1?"  "+time(effect.getDuration()*50L):"")));
        }
        tooltip.add(Text.literal(note).withColor(MUTED & 0xFFFFFF));
    }

    private void gear(DrawContext c, PlayerLog p,int start) {
        boolean history=tab==1;
        int pitch=Math.clamp((bottom-start)/6,26,38);
        int n=Math.max(1,(bottom-start)/pitch);
        int total=history?p.held.size():6+p.armor.size();
        maxOffset=Math.max(0,total-n);
        offset=Math.clamp(offset,0,maxOffset);
        if(total==0) {
            center(c,"No items seen yet",dx+dw/2,start+24,MUTED);
            return;
        }
        scrollMark(c,end+3,start,n*pitch-4,offset,n,total);
        for(int i=0;i<n && offset+i<total;i++) {
            int idx=offset+i,b=start+i*pitch;
            int height=pitch-(pitch>=32?5:3),mid=b+height/2;
            PlayerLog.Entry entry=history?p.held.get(idx):idx<6?null:p.armor.get(idx-6);
            EquipmentSlot slot=entry==null?PlayerLog.SLOTS.get(idx):entry.slot();
            ItemStack stack=entry==null?p.current.getOrDefault(slot,ItemStack.EMPTY):entry.stack();
            boolean hot=hit(dx,b,dw,height);
            String note=entry==null?(p.nearby?"Equipped":"Last seen"):history?time(now-entry.when())+" ago":"Previous";
            String name=stack.isEmpty()?"Empty":stack.getName().getString();
            String qty=history || (!stack.isEmpty() && stack.getCount()>1)?"x"+stack.getCount():"";
            List<String> enchant=stack.isEmpty()?List.of():enchantments(stack);
            int iconWidth=pitch>=32?34:27;
            int nameX=dx+iconWidth+6;
            ui.box(c,dx,b,dw,height,5,hot?BLUE:ROW);
            ui.box(c,dx,b,iconWidth,height,5,hot?HOVER_BLUE:WELL);
            if(!stack.isEmpty()) c.drawItem(stack,dx+(iconWidth-16)/2,mid-8);
            else ui.icon(c,Icon.OFF,dx+(iconWidth-12)/2,mid-6,12,DIM);
            boolean wide=dw>=294;
            int amountWidth=qty.isEmpty()?0:ui.width(qty,true)+14;
            String badge=wide?(qty.isEmpty()?slot(slot):qty):qty;
            int badgeWidth=badge.isEmpty()?0:ui.width(badge,true)+14;
            int right=end-badgeWidth-8;
            if(!badge.isEmpty()) {
                ui.box(c,right,mid-7,badgeWidth,14,7,hot?0xFF3381FC:CHIP);
                center(c,badge,right+badgeWidth/2,mid-4,hot?PAPER:MUTED);
            }
            String description=history?slot(slot)+"   "+note:
                entry!=null?"Previous":!enchant.isEmpty()?String.join(", ",enchant):!p.nearby?"Last seen":"";
            if(wide) {
                int col=dx+Math.clamp(dw/2,144,177);
                int maxName=description.isEmpty()?right-6:col-8;
                strong(c,ui.fit(name,maxName-nameX,true),nameX,mid-4,stack.isEmpty()&&!hot?DIM:PAPER);
                label(c,ui.fit(description,right-col-6,false),col,mid-4,hot?PALE:entry!=null&&!history?GOLD:MUTED);
            } else {
                strong(c,ui.fit(name,end-nameX-amountWidth-12,true),nameX,mid-9,stack.isEmpty()&&!hot?MUTED:PAPER);
                String sub=slot(slot)+(entry==null && p.nearby?"":"   "+note);
                if(!enchant.isEmpty() && !history) sub+="   "+String.join(", ",enchant);
                label(c,ui.fit(sub,end-nameX-amountWidth-12,false),nameX,mid+1,hot?PALE:MUTED);
            }
            if(hot) stackTip(stack,slot(slot)+" / "+(entry!=null&&!history?"Removed "+time(now-entry.when())+" ago":note));
        }
    }

    private void statistics(DrawContext c,PlayerLog p,int start) {
        Supply[] types=Supply.values();
        int pitch=Math.clamp((bottom-start-13)/types.length,17,36);
        int n=Math.max(1,(bottom-start-13)/pitch);
        maxOffset=Math.max(0,types.length-n);
        offset=Math.clamp(offset,0,maxOffset);
        int last=end-(dw>245?32:19), used=last-(dw>245?70:39);
        label(c,"Item",dx+6,start+1,MUTED);
        center(c,"Used",used,start+1,MUTED);
        center(c,"Last",last,start+1,MUTED);
        if(hit(dx,start,dw,13)) tip("Used counts observed throws and","estimated completed drinks or meals.","Last is the last held stack size.");
        scrollMark(c,end+3,start+13,n*pitch-3,offset,n,types.length);
        for(int i=0;i<n && i+offset<types.length;i++) {
            Supply type=types[i+offset];
            PlayerLog.Counter data=p.counters.get(type);
            int b=start+13+i*pitch,h=pitch-(pitch>=28?4:pitch>=19?2:1),mid=b+h/2;
            boolean hot=hit(dx,b,dw,h);
            int iw=dw>=245?32:24;
            ui.box(c,dx,b,dw,h,4,hot?BLUE:ROW);
            ui.box(c,dx,b,iw,h,4,hot?HOVER_BLUE:WELL);
            c.drawItem(icons.get(type),dx+(iw-16)/2,mid-8);
            strong(c,ui.fit(type.label,used-dx-iw-24,true),dx+iw+4,mid-4,PAPER);
            center(c,Integer.toString(data.uses),used,mid-4,hot?PAPER:data.uses>0?SKY:MUTED);
            center(c,data.last.isEmpty()?"-":Integer.toString(data.last.getCount()),last,mid-4,hot?PALE:MUTED);
            if(hot) {
                if(data.last.isEmpty()) tip(type.label,"No held stack seen");
                else stackTip(data.last,"Last observed stack / "+data.uses+" used");
            }
        }
    }

    @Override public boolean mouseClicked(Click click, boolean twice) {
        if(click.button()==0) {
            if(KitWatch.enabled() && click.x()>=x+pad && click.x()<split-5
                    && click.y()>=top+5 && click.y()<top+25) {
                setFocused(search);
                if (click.x()>=split-22 && !search.getText().isEmpty()) search.setText("");
                else if (click.x()<search.getX()) search.setCursorToStart(false);
                else {
                    search.onClick(click,twice);
                    setDragging(true);
                }
                return true;
            }
            setFocused(null);
            for(Target t:targets) if(t.inside(click.x(),click.y())) { t.action.run(); return true; }
        }
        if(KitWatch.openScreenKey().matchesMouse(click)) { close(); return true; }
        return super.mouseClicked(click,twice);
    }

    @Override public boolean mouseScrolled(double a,double b,double horizontal,double vertical) {
        if(!KitWatch.enabled() || vertical==0 || b<top || b>=bottom || a<x || a>=x+w) return false;
        int amount=vertical>0?-1:1;
        if(a<split) first=Math.clamp(first+amount,0,maxFirst);
        else offset=Math.clamp(offset+amount,0,maxOffset);
        return true;
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (KitWatch.enabled() && input.key()==GLFW.GLFW_KEY_F && input.hasCtrlOrCmd()) {
            setFocused(search);
            search.setCursorToEnd(false);
            search.setSelectionEnd(0);
            return true;
        }
        if (search.isFocused()) {
            switch(input.key()) {
                case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> setFocused(null);
                default -> search.keyPressed(input);
            }
            return true;
        }
        if (KitWatch.openScreenKey().matchesKey(input)) { close(); return true; }
        if (!KitWatch.enabled()) return super.keyPressed(input);
        switch (input.key()) {
            case GLFW.GLFW_KEY_LEFT -> section((tab+2)%3);
            case GLFW.GLFW_KEY_RIGHT -> section((tab+1)%3);
            case GLFW.GLFW_KEY_UP -> offset=Math.max(0,offset-1);
            case GLFW.GLFW_KEY_DOWN -> offset=Math.min(maxOffset,offset+1);
            default -> {return super.keyPressed(input);}
        }
        return true;
    }
}
