package local.kitwatch;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.lang.reflect.*;
import java.util.*;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.OrderedText;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.network.*;
import net.minecraft.client.option.*;
import net.minecraft.client.util.*;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.*;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.entity.projectile.thrown.*;
import net.minecraft.item.*;
import net.minecraft.network.packet.s2c.play.*;
import net.minecraft.potion.Potions;
import net.minecraft.registry.BuiltinRegistries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sun.misc.Unsafe;

public final class ClientTest implements PreLaunchEntrypoint {
    private static int checks;
    private static ItemStack helmet;
    private static final UUID ID=new UUID(1,1);
    private static final CallbackInfo CI=new CallbackInfo("fixture",false);

    private static void check(boolean ok,String name) {
        if(!ok) throw new AssertionError(name);
        checks++;
    }

    @Override public void onPreLaunch() {
        try {
            net.minecraft.SharedConstants.createGameVersion();
            net.minecraft.Bootstrap.initialize();
            var enchants=BuiltinRegistries.createWrapperLookup().getOrThrow(RegistryKeys.ENCHANTMENT);
            helmet=new ItemStack(Items.DIAMOND_HELMET);
            helmet.addEnchantment(enchants.getOrThrow(Enchantments.PROTECTION),4);
            helmet.addEnchantment(enchants.getOrThrow(Enchantments.UNBREAKING),3);
            models();
            hotbar();
            timeout();
            integration();
            System.out.println("PASS "+checks+" checks covering tracking, timers, controls, widgets and Fabric hooks");
            System.exit(0);
        } catch(Throwable t) { t.printStackTrace(); System.exit(1); }
    }

    private static void models() {
        var p=new PlayerLog(ID);
        ItemStack apple=new ItemStack(Items.GOLDEN_APPLE,14);
        p.observe(EquipmentSlot.MAINHAND,apple,10);
        p.observe(EquipmentSlot.MAINHAND,apple,20);
        apple.decrement(1);
        p.observe(EquipmentSlot.MAINHAND,apple,30);
        p.observe(EquipmentSlot.OFFHAND,new ItemStack(Items.ENDER_PEARL,9),40);
        check(p.held.size()==3 && p.held.get(2).stack().getCount()==14,"independent stack copies, repeated ticks ignored");
        check(p.counters.get(Supply.APPLE).last.getCount()==13,"last seen, never summing repeated sightings");
        check(p.counters.get(Supply.PEARL).last.getCount()==9 && p.counters.get(Supply.PEARL).uses==0,"offhand stack is not usage");
        p.observe(EquipmentSlot.MAINHAND,ItemStack.EMPTY,50);
        p.observe(EquipmentSlot.MAINHAND,apple,60);
        check(p.held.size()==4 && p.held.getFirst().when()==60,"switching back recorded");
        p.observe(EquipmentSlot.HEAD,helmet,70);
        ItemStack worn=helmet.copy(); worn.setDamage(17);
        p.observe(EquipmentSlot.HEAD,worn,75);
        check(p.armor.isEmpty(),"durability changes keep current armor");
        p.observe(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET),80);
        check(p.armor.size()==1 && p.armor.getFirst().stack().getDamage()==17,"old helmet preserved");
        var lines=KitScreen.enchantments(p.armor.getFirst().stack());
        check(lines.size()==2 && lines.stream().anyMatch(x->x.endsWith(" 4")) && lines.stream().anyMatch(x->x.endsWith(" 3")),"both enchantments and their levels retained");
        p.observe(EquipmentSlot.HEAD,ItemStack.EMPTY,90);
        check(p.armor.size()==2 && p.current.get(EquipmentSlot.HEAD).isEmpty(),"unequip captured");

        p.use(apple,Hand.OFF_HAND,4,32);
        p.use(ItemStack.EMPTY,null,0,0);
        check(p.counters.get(Supply.APPLE).uses==0,"cancelled eating");
        p.use(apple,Hand.OFF_HAND,31,32);
        p.use(ItemStack.EMPTY,null,0,0);
        check(p.counters.get(Supply.APPLE).uses==1,"completed offhand apple");
        p.use(apple,Hand.MAIN_HAND,31,32);
        p.use(apple,Hand.MAIN_HAND,1,32);
        check(p.counters.get(Supply.APPLE).uses==2,"restarted animation");
        p.finishUse();
        p.finishUse();
        p.use(ItemStack.EMPTY,null,0,0);
        check(p.counters.get(Supply.APPLE).uses==3,"explicit status counted once");
        p.use(apple,Hand.OFF_HAND,32,32);
        p.leave();
        p.use(ItemStack.EMPTY,null,0,0);
        check(p.counters.get(Supply.APPLE).uses==3,"leaving range never confirms active use");
        p.count(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        check(p.counters.get(Supply.ENCHANTED).uses==1 && p.counters.get(Supply.APPLE).uses==3,"distinct apples");
        var speed=PotionContentsComponent.createStack(Items.POTION,Potions.LONG_SWIFTNESS);
        p.observe(EquipmentSlot.MAINHAND,speed,200);
        p.use(speed,Hand.MAIN_HAND,31,32);
        p.use(ItemStack.EMPTY,null,0,0);
        check(p.counters.get(Supply.SPEED).uses==1 && p.counters.get(Supply.SPEED).last.isOf(Items.POTION),"speed drink");
        check(Supply.types(PotionContentsComponent.createStack(Items.SPLASH_POTION,Potions.STRONG_STRENGTH)).equals(EnumSet.of(Supply.STRENGTH)),"strength II");
        check(Supply.types(PotionContentsComponent.createStack(Items.LINGERING_POTION,Potions.HEALING)).equals(EnumSet.of(Supply.HEALTH)),"lingering healing");
        for (Item item: List.of(Items.POTION,Items.SPLASH_POTION,Items.LINGERING_POTION,Items.TIPPED_ARROW))
            check(Supply.types(PotionContentsComponent.createStack(item,Potions.REGENERATION)).isEmpty(),"other potion ignored");
        check(Supply.types(PotionContentsComponent.createStack(Items.TIPPED_ARROW,Potions.HEALING)).isEmpty(),"arrow isn't a potion");
        for(int i=1;i<=600;i++) p.observe(EquipmentSlot.MAINHAND,new ItemStack(Items.DIRT,1+i%60),i);
        check(p.held.size()==512 && p.held.getFirst().when()==600,"bounded history keeps newest entries");
    }

    private static void hotbar() {
        PlayerLog p=new PlayerLog(ID);
        EquipmentSlot main=EquipmentSlot.MAINHAND;
        check(p.hotbar.length==9 && p.selectedSlot==-1 && Arrays.stream(p.hotbar).allMatch(Objects::isNull),"nine empty slots");
        ItemStack sword=new ItemStack(Items.DIAMOND_SWORD);
        p.observe(main,sword,1);
        p.observe(main,new ItemStack(Items.DIAMOND_AXE),2);
        p.observe(main,sword,3);
        check(p.hotbar[0].stack().isOf(Items.DIAMOND_SWORD) && p.hotbar[1].stack().isOf(Items.DIAMOND_AXE)
            && p.selectedSlot==0 && p.hotbar[2]==null,"sword, axe, sword uses two stable slots");
        sword.setDamage(23);
        p.observe(main,sword,4);
        check(p.selectedSlot==0 && p.hotbar[0].stack().getDamage()==23 && p.hotbar[2]==null,"durability refreshes in place");
        var apples = new ItemStack(Items.GOLDEN_APPLE,7);
        p.observe(main,apples,5);
        apples.decrement(1);
        p.observe(main,apples,6);
        apples.decrement(1);
        check(p.hotbar[2].stack().getCount()==6 && p.hotbar[3]==null,"copy count changes without adding a slot");
        p.observe(EquipmentSlot.OFFHAND,new ItemStack(Items.ENDER_PEARL,10),7);
        check(p.hotbar[3]==null && p.selectedSlot==2,"offhand never takes main slots");
        p.observe(main,ItemStack.EMPTY,8);
        check(p.selectedSlot==-1 && p.hotbar[2].stack().getCount()==6 && p.hotbar[2].when()==6,"empty hand clears only selection");
        p.observe(main,PotionContentsComponent.createStack(Items.POTION,Potions.STRENGTH),9);
        p.observe(main,PotionContentsComponent.createStack(Items.POTION,Potions.SWIFTNESS),9);
        check(p.selectedSlot==4,"different potion effects stay separate");
        p.observe(main,helmet,9);
        p.observe(main,new ItemStack(Items.DIAMOND_HELMET),9);
        check(p.selectedSlot==6 && KitScreen.enchantments(p.hotbar[5].stack()).size()==2,"distinct enchantments get their own slots");
        p.observe(main,new ItemStack(Items.COBWEB),9);
        p.observe(main,new ItemStack(Items.DIRT),9);
        check(p.selectedSlot==8,"fills through ninth slot");
        p.observe(main,new ItemStack(Items.DIAMOND_AXE),9);
        p.observe(main,new ItemStack(Items.OBSIDIAN),9);
        check(p.selectedSlot==0 && p.hotbar[1].stack().isOf(Items.DIAMOND_AXE) &&
            p.hotbar[0].stack().isOf(Items.OBSIDIAN),"tenth item replaces least recently held");
        check(p.held.stream().anyMatch(e->e.stack().isOf(Items.DIAMOND_SWORD)),"evicted item stays in history");
    }

    private static void timeout() {
        check(KitWatch.parse("10\n")==10 && KitWatch.parse("1")==1 && KitWatch.parse("bad")==5,"timer parsing");
        for(int minutes:List.of(1,5,10)) {
            var r=new Roster();
            r.minutes=minutes;
            long window=minutes*60000L;
            var p=r.enter(ID,0);
            p.observe(EquipmentSlot.CHEST,new ItemStack(Items.ELYTRA),0);
            p.observe(EquipmentSlot.MAINHAND,new ItemStack(Items.ENDER_PEARL,8),0);
            p.count(new ItemStack(Items.ENDER_PEARL));
            r.removeAbsent(Set.of(),window-1);
            check(!p.nearby && r.logs.get(ID)==p,"before expiration");
            check(r.enter(ID,window-1)==p && p.hotbar[0].stack().getCount()==8,"return preserves observations and hotbar");
            p.observe(EquipmentSlot.MAINHAND,new ItemStack(Items.GOLDEN_APPLE,3),window-1);
            check(p.hotbar[0].when()==0 && p.hotbar[1].when()==window-1,"a different stack on return preserves the old timestamp");
            r.removeAbsent(Set.of(),window);
            check(r.enter(ID,2*window-1)!=p,"record expires at threshold even if re-entry precedes purge");
            var fresh=r.logs.get(ID);
            check(fresh.selectedSlot==-1 && Arrays.stream(fresh.hotbar).allMatch(Objects::isNull),"timeout clears slots");
            check(fresh.current.isEmpty() && fresh.held.isEmpty() && fresh.counters.get(Supply.PEARL).uses==0,"gear, history and stats clear together");
            r.removeAbsent(Set.of(),3*window);
            check(r.logs.isEmpty(),"automatic purge");
        }
    }

    private static void integration() throws Exception {
        Client client=alloc(Client.class);
        field(MinecraftClient.class,"instance").set(null,client);
        field(MinecraftClient.class,"textRenderer").set(client,new Font());
        field(MinecraftClient.class,"options").set(client,alloc(Options.class));
        client.player=alloc(Local.class);
        World world=alloc(World.class);
        client.world=world;
        world.entities=new HashMap<>();
        var handler=alloc(ClientPlayNetworkHandler.class);
        field(ClientPlayNetworkHandler.class,"world").set(handler,world);
        Remote a=remote(world,1,"Alex",1), b=remote(world,2,"Bryn",2), far=remote(world,3,"Far",30);
        world.roster=List.of(client.player,a,b,far);
        client.handler=handler;
        PlayerListEntry entry=alloc(PlayerListEntry.class);
        entry.setDisplayName(Text.literal("CloudNine"));
        field(ClientPlayNetworkHandler.class,"playerListEntries").set(handler,Map.of(a.getUuid(),entry));
        KitWatch.clear();
        Path preferences=Path.of("config/kitwatch-timeout.txt");
        var saved=Files.exists(preferences)?Files.readAllLines(preferences):List.<String>of();
        check(KitWatch.enabled()==(saved.size()<2 || !saved.get(1).equals("off"))
            && KitWatch.roster.minutes==(saved.isEmpty()?5:KitWatch.parse(saved.getFirst())),"startup preferences");
        if (!KitWatch.enabled()) KitWatch.toggle();
        KitWatch.roster.minutes=5;
        field(GameOptions.class,"allKeys").set(client.options,new KeyBinding[0]);
        Method register=hook(GameOptions.class,"registerControls");
        register.invoke(client.options,CI); register.invoke(client.options,CI);
        check(client.options.allKeys.length==1,"registered once");
        var tick=hook(MinecraftClient.class,"tick");
        KeyBinding.onKeyPressed(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_Y));
        tick.invoke(client,CI);
        check(client.currentScreen instanceof KitScreen,"Y opens browser");
        check(KitWatch.roster.logs.size()==2 && !KitWatch.roster.logs.containsKey(far.getUuid()),"range filter and self exclusion");
        KitScreen screen=(KitScreen)client.currentScreen;
        field(KitScreen.class,"ui").set(screen,new RecordingUi());
        PlayerLog log=KitWatch.roster.logs.get(a.getUuid());
        check(log.name.equals("Alex") && log.skin!=null,"real skin and name selection");
        var equipment=hook(ClientPlayNetworkHandler.class,"equipment");
        a.hand=new ItemStack(Items.ENDER_PEARL,16);
        equipment.invoke(handler,new EntityEquipmentUpdateS2CPacket(1,List.of()),CI);
        a.hand=new ItemStack(Items.GOLDEN_APPLE,7);
        equipment.invoke(handler,new EntityEquipmentUpdateS2CPacket(1,List.of()),CI);
        a.head=helmet;
        tick.invoke(client,CI);
        check(log.held.size()==2 && log.held.get(1).stack().getCount()==16,"multiple actual equipment callbacks per tick");
        check(log.current.get(EquipmentSlot.HEAD).getEnchantments().getEnchantmentEntries().size()==2,"current helmet");
        check(KitWatch.roster.logs.get(b.getUuid()).held.isEmpty(),"independent players");
        a.eating=true; tick.invoke(client,CI);
        a.eating=false; tick.invoke(client,CI);
        check(log.counters.get(Supply.APPLE).uses==1,"completed apple from real tick handler");
        var spawn=hook(ClientPlayNetworkHandler.class,"spawn");
        var pearl=alloc(Pearl.class); pearl.owner=a; pearl.setUuid(new UUID(2,42));
        world.entities.put(42,pearl);
        var packet=new EntitySpawnS2CPacket(42,pearl.getUuid(),0,0,0,0,0,EntityType.ENDER_PEARL,1,Vec3d.ZERO,0);
        spawn.invoke(handler,packet,CI);spawn.invoke(handler,packet,CI);
        check(log.counters.get(Supply.PEARL).uses==1,"one pearl per projectile UUID");
        var potion=alloc(Splash.class); potion.owner=b; potion.setUuid(new UUID(2,43));
        potion.stack=new ItemStack(Items.SPLASH_POTION);
        world.entities.put(43,potion);
        spawn.invoke(handler,new EntitySpawnS2CPacket(43,potion.getUuid(),0,0,0,0,0,EntityType.SPLASH_POTION,2,Vec3d.ZERO,0),CI);
        potion.stack=PotionContentsComponent.createStack(Items.SPLASH_POTION,Potions.STRONG_HEALING);
        Method metadata=hook(ClientPlayNetworkHandler.class,"metadata");
        for(int i=0;i<2;i++) metadata.invoke(handler,new EntityTrackerUpdateS2CPacket(43,List.of()),CI);
        check(KitWatch.roster.logs.get(b.getUuid()).counters.get(Supply.HEALTH).uses==1 && log.counters.get(Supply.HEALTH).uses==0,"delayed potion metadata once for owner");
        hook(ClientPlayNetworkHandler.class,"status");
        gui(screen,log);
        world.roster=List.of(b);
        tick.invoke(client,CI);
        check(!log.nearby,"record kept while away");
        world.roster=List.of(a,b);
        tick.invoke(client,CI);
        check(log.nearby && log.counters.get(Supply.PEARL).uses==1,"re-entry before timer");
        Canvas canvas=alloc(Canvas.class);
        canvas.labels=new ArrayList<>();
        screen.width=320;screen.height=240;canvas.render(screen);
        click(screen,40,49);type(screen,"Bryn");canvas.render(screen);
        click(screen,252,16);
        check(!KitWatch.enabled() && KitWatch.roster.logs.isEmpty(),"off immediately clears all players");
        Path config=Path.of("config/kitwatch-timeout.txt");
        check(Files.readAllLines(config).equals(List.of("5","off")),"only timer and disabled state persisted");
        canvas.render(screen);
        check(canvas.labels.contains("Off") && canvas.labels.contains("Enable Armor & Hotbar Tracker")
            && canvas.heads==0 && canvas.items.isEmpty() && screen.getFocused()==null,"disabled screen and cleared focus");
        check(((List<?>)field(KitScreen.class,"players").get(screen)).isEmpty()
            && field(KitScreen.class,"selected").get(screen)==null,"no retained sidebar records");
        world.blockLookups=true;
        equipment.invoke(handler,new EntityEquipmentUpdateS2CPacket(1,List.of()),CI);
        spawn.invoke(handler,packet,CI);
        metadata.invoke(handler,new EntityTrackerUpdateS2CPacket(43,List.of()),CI);
        KitWatch.status(world,a,EntityStatuses.SWAP_HANDS);
        tick.invoke(client,CI);
        check(KitWatch.roster.logs.isEmpty(),"all off paths idle");
        client.currentScreen=null;
        KeyBinding.onKeyPressed(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_Y));
        tick.invoke(client,CI);
        check(client.currentScreen instanceof KitScreen && !KitWatch.enabled(),"Y opens while disabled");
        KitScreen off=(KitScreen)client.currentScreen;
        field(KitScreen.class,"ui").set(off,new RecordingUi());
        off.width=320;off.height=240;off.init();canvas.render(off);
        click(off,160,154);canvas.render(off);
        check(KitWatch.enabled() && KitWatch.roster.logs.isEmpty() && canvas.labels.contains("Search"),"turning back on starts fresh");
        check(Files.readAllLines(config).equals(List.of("5","on")),"on setting persisted");
        world.blockLookups=false;
        tick.invoke(client,CI);
        canvas.render(off);
        var fresh=KitWatch.roster.logs.get(a.getUuid());
        check(fresh!=log && fresh.counters.get(Supply.PEARL).uses==0 && fresh.held.size()==1
            && canvas.labels.contains("Bryn") && canvas.labels.contains("Alex"),"scan resumes without earlier history");
        click(off,252,16);canvas.render(off);click(off,252,16);
        check(KitWatch.enabled(),"same switch turns tracking back on");
        tick.invoke(client,CI);
        hook(MinecraftClient.class,"clear").invoke(client,CI);
        check(KitWatch.roster.logs.isEmpty(),"disconnect");
        expiredRows(client,world,a,b);
    }
    private static void expiredRows(Client client, World world, Remote a, Remote b) throws Exception {
        KitWatch.clear();
        var c=alloc(Canvas.class);
        c.labels=new ArrayList<>();
        var s=new KitScreen();
        field(KitScreen.class,"ui").set(s,new RecordingUi());
        client.currentScreen=s;
        s.width=320; s.height=240; s.init();
        var original=a.profile;
        var named=remote(world,21,"Rowan",1);
        var blank=remote(world,22,"   ",1);
        var hidden=remote(world,23,"\u00a7r\u200B\u00A0\u2800",1);
        world.roster=List.of(named,blank,hidden);
        KitWatch.tick(client);
        c.render(s);
        int namedHeads=c.heads;
        check(c.labels.contains("Near 1") && c.labels.contains(named.profile.name())
            && KitWatch.roster.logs.size()==1,"head and distance without a visible player name");
        KitWatch.equipped(world,blank.getId());
        KitWatch.equipped(world,hidden.getId());
        check(KitWatch.roster.logs.size()==1,"equipment events cannot create anonymous rows");
        check(PlayerLog.visibleName("").isEmpty() && PlayerLog.visibleName(null).isEmpty()
            && PlayerLog.visibleName("\u200B\u200D\u3164").isEmpty(),"empty and invisible profiles skipped");
        check(PlayerLog.visibleName("\u6797").equals("\u6797"),"readable Unicode name kept");
        var valid=remote(world,24,"\u00a7bZoe\u00a7r",1);
        world.roster=List.of(named,valid);
        KitWatch.tick(client);
        c.render(s);
        check(c.labels.contains("Zoe") && c.labels.contains("Near 2"),"preserve readable names with formatting");
        for(int minutes:List.of(1,5,10)) {
            KitWatch.clear();
            KitWatch.roster.minutes=minutes;
            a.profile=original;
            a.hand=new ItemStack(Items.ENDER_PEARL,12);
            world.roster=List.of(a,b);
            KitWatch.tick(client);
            var prior=KitWatch.roster.logs.get(a.getUuid());
            world.roster=List.of(b);
            world.entities.remove(a.getId());
            KitWatch.tick(client);
            c.render(s);
            check(c.labels.contains("Near 1") && c.labels.contains("Away 1")
                && c.heads==namedHeads,"one head after leaving range");
            click(s,82,73); c.render(s);
            check(c.labels.contains("Alex") && c.heads==namedHeads && c.labels.contains("Armor"),
                "retain named row and detail until timeout "+minutes);
            prior.lastSeen=Util.getMeasuringTimeMs()-KitWatch.roster.timeout();
            // The screen can render between the timer boundary and the next game tick.
            c.render(s);
            check(c.heads==0 && c.labels.contains("Away 0") && !c.labels.contains("Alex")
                && !c.labels.contains("Armor") && c.labels.contains("No recent players"),
                "timer removes row and detail heads together "+minutes);
            check(field(KitScreen.class,"selected").get(s)==null &&
                !s.mouseClicked(new Click(22,99,new MouseInput(0,0)),false),"expired head has no click target");
            var pearl=alloc(Pearl.class);
            pearl.owner=a;
            pearl.setUuid(new UUID(46,minutes));
            world.entities.put(46,pearl);
            KitWatch.spawn(world,46);
            check(!prior.nearby && KitWatch.roster.logs.get(a.getUuid())==prior,
                "projectile with unloaded owner does not recreate the row");
            world.entities.put(a.getId(),a);
            a.profile=new GameProfile(a.getUuid(),"\u00a77\u200B");
            world.roster=List.of(a,b);
            KitWatch.equipped(world,a.getId());
            KitWatch.tick(client);
            click(s,30,73); c.render(s);
            check(!KitWatch.roster.logs.containsKey(a.getUuid()) && c.heads==namedHeads
                && c.labels.contains("Near 1") && c.labels.contains("Bryn"),"expired name cannot return as a head");
            a.profile=original;
            a.hand=ItemStack.EMPTY;
            KitWatch.tick(client); c.render(s);
            var current=KitWatch.roster.logs.get(a.getUuid());
            check(current!=null && current!=prior && current.selectedSlot==-1 && current.held.isEmpty()
                && c.labels.contains("Alex") && c.labels.contains("Near 2"),"real return has one fresh row");
        }
        // Keep one recent player while the currently selected player expires.
        KitWatch.roster.minutes=1;
        world.roster=List.of();
        KitWatch.tick(client);
        c.render(s);
        click(s,82,73); c.render(s);
        KitWatch.roster.logs.get(a.getUuid()).lastSeen=Util.getMeasuringTimeMs()-60000L;
        c.render(s);
        check(c.labels.contains("Bryn") && c.labels.contains("Away 1") && c.heads==namedHeads
            && b.getUuid().equals(field(KitScreen.class,"selected").get(s)),"visible selection advances on expiration");
        click(s,218,17); c.render(s);
        check(KitWatch.roster.minutes==5 && !KitWatch.roster.logs.containsKey(a.getUuid())
            && c.labels.contains("Away 1"),"lengthening timer never revives expired rows");
        KitWatch.clear();
    }

    private static void gui(KitScreen s, PlayerLog p) throws Exception {
        Canvas c=alloc(Canvas.class);
        c.labels=new ArrayList<>();
        s.width=320; s.height=240; s.init();
        c.render(s);
        check(c.labels.contains("Alex") && c.labels.contains("Bryn") && c.heads>=3,"names and player heads");
        check(s.getTitle().getString().equals("Armor & Hotbar Tracker") && c.labels.contains("Armor & Hotbar Tracker"),
            "renamed screen and full header");
        check(c.atlasQuads>100,"custom interface uses the UI atlas");
        check(c.labels.contains("Armor") && c.labels.contains("Statistics") && c.labels.contains("Held items"),"tabs");
        s.render(c,136,98,0);
        check(c.tooltip!=null && c.tooltip.size()>=4,"enchantments on hover");
        click(s,35,125); c.render(s);
        check(new UUID(1,2).equals(field(KitScreen.class,"selected").get(s)),"name opens another player's detail");
        click(s,21,95); c.render(s);
        check(p.id.equals(field(KitScreen.class,"selected").get(s)),"head opens detail");
        click(s,211,74); c.render(s);
        check(c.bar==9 && c.selectedX==1 && c.labels.contains("History"),"held tab opens to nine slots with slot 2 selected");
        check(c.items.equals(List.of(Items.ENDER_PEARL,Items.GOLDEN_APPLE,Items.GOLDEN_APPLE)) &&
            c.labels.contains("16") && c.labels.contains("7"),"quantity overlays and main hand");
        s.render(c,135,125,0);
        check(c.tooltip!=null && c.tooltip.getFirst().getString().endsWith("x16"),"hover first item");
        click(s,35,125); c.render(s);
        check(c.bar==9 && c.items.isEmpty() && c.selectedX==-100,"other player has empty bar");
        click(s,21,95); c.render(s);
        check(c.selectedX==1,"return to first player's slots");
        p.leave();
        click(s,82,73);c.render(s);
        check(c.bar==9 && c.selectedX==-100 && c.items.contains(Items.GOLDEN_APPLE),"away retains last items without a live highlight");
        p.nearby=true;
        click(s,30,73);c.render(s);
        check(c.selectedX==1,"rejoining restores selection");
        p.observe(EquipmentSlot.OFFHAND,helmet,Util.getMeasuringTimeMs());
        c.render(s);
        check(c.items.size()==4 && c.items.getLast()==Items.DIAMOND_HELMET && c.labels.contains("Offhand"),"separate offhand icon");
        p.observe(EquipmentSlot.OFFHAND,ItemStack.EMPTY,Util.getMeasuringTimeMs());
        for(int width:List.of(300,320,460,550,800)) {
            s.width=width; s.height=width==300?200:width==320?220:350;
            c.render(s);
            check(c.labels.contains("Armor & Hotbar Tracker"),"full title at width "+width);
            check(c.bar==9 && c.selectedX==1 && c.matrices.m00()==1,"scaling restored "+width);
        }
        s.width=320;s.height=240;c.render(s);
        click(s,280,96);c.render(s);
        check(c.labels.contains("x16") && c.labels.contains("x7") && c.bar==0,"history still shows both quantities");
        click(s,280,96);c.render(s);
        check(c.bar==9 && !c.labels.contains("x16"),"return to hotbar");
        click(s,278,74); c.render(s);
        check(c.labels.containsAll(List.of("Used","Last","16","7","Healing","Strength","Speed")),"both stat columns");
        s.height=220;
        c.render(s);
        check(s.mouseScrolled(199,133,0,-1),"scroll stats");
        c.render(s);
        check(c.labels.contains("Healing"),"last row reachable");
        s.height=240; c.render(s);
        click(s,218,17); c.render(s);
        check(KitWatch.roster.minutes==10,"cycle timer");
        click(s,218,17); c.render(s);
        check(KitWatch.roster.minutes==1,"one minute option");
        click(s,218,17); c.render(s);
        check(KitWatch.roster.minutes==5,"five minute option");
        click(s,82,73); c.render(s);
        check(c.labels.contains("No recent players"),"away empty state");
        click(s,30,73); c.render(s);
        click(s,42,49);
        type(s,"sKy");
        c.render(s);
        check(c.labels.contains("sKy"),"focused query uses the interface font");
        check(c.labels.contains("SkyFire") && !c.labels.contains("Alex") && c.labels.contains("Near 1"),
            "partial display name match, mixed case, no hidden selection");
        check(new UUID(1,2).equals(field(KitScreen.class,"selected").get(s)) &&
            MinecraftClient.getInstance().currentScreen==s,"Y inside search keeps the screen open");
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_LEFT,0,0));
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_RIGHT,0,0));
        type(s,"zzz");
        c.render(s);
        check(c.labels.contains("No matches") && c.heads==0 && !c.labels.contains("Statistics"),"empty filter hides details");
        for (int i=0;i<3;i++) s.keyPressed(new KeyInput(GLFW.GLFW_KEY_BACKSPACE,0,0));
        c.render(s);
        check(c.labels.contains("SkyFire") && c.labels.contains("Statistics"),"editing search restores matches without changing tabs");
        s.width=620;s.height=400;c.render(s);
        check(c.labels.contains("SkyFire") && !c.labels.contains("Alex"),"search survives resize");
        s.width=320;s.height=240;c.render(s);
        click(s,100,49); c.render(s);
        check(c.labels.contains("Alex") && c.labels.contains("Bryn"),"clear search");
        type(s,"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaax");
        c.render(s);
        check(c.labels.contains("No matches") && c.labels.stream().anyMatch(str->str.endsWith("ax")),"long search scrolls to the caret");
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_HOME,0,0));c.render(s);
        check(c.labels.stream().anyMatch(str->str.startsWith("aaaa") && str.endsWith("aaaa")),"home reveals first characters");
        click(s,100,49);c.render(s);
        type(s,"aLe");
        c.render(s);
        check(c.labels.contains("Alex") && !c.labels.contains("Bryn"),"profile match");
        p.leave();
        click(s,82,73);c.render(s);
        check(c.labels.contains("Alex") && c.labels.contains("Away 1"),"filter in Away");
        p.nearby=true;
        click(s,30,73);c.render(s);
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_F,0,GLFW.GLFW_MOD_CONTROL));
        type(s,"cLoUd");
        c.render(s);
        check(c.labels.contains("CloudNine") && c.labels.contains("Near 1"),"Ctrl+F replaces query and finds player list nickname");
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_ENTER,0,0));
        check(s.getFocused()==null,"enter releases search");
        click(s,100,49);c.render(s);
        s.keyPressed(new KeyInput(GLFW.GLFW_KEY_ESCAPE,0,0));
        check(s.getFocused()==null && MinecraftClient.getInstance().currentScreen==s,"Escape releases search first");
        for(int i=4;i<=40;i++) {
            var extra=KitWatch.roster.enter(new UUID(8,i),Util.getMeasuringTimeMs());
            extra.name="User"+i; extra.skin=p.skin;
        }
        c.render(s);
        click(s,99,221); c.render(s);
        check(!c.labels.contains("Bryn"),"next player page");
        click(s,42,49); type(s,"user40");c.render(s);
        check(c.labels.contains("User40") && c.labels.contains("Near 1"),"filter resets scrolled list");
        click(s,100,49);c.render(s);
        check(c.labels.stream().filter("User40"::equals).count()==2,"clearing search keeps the current player visible");
        s.width=650; s.height=390; c.render(s);
        check(c.labels.contains("Healing"),"wide layout");
        for(int i=1;i<=4;i++) {
            try(var in=ClientTest.class.getResourceAsStream("/assets/kitwatch/textures/ui"+i+".png")) {
                var png=javax.imageio.ImageIO.read(in);
                check(png.getWidth()==i*256 && png.getHeight()==i*256,"font and icon atlas "+i);
            }
        }
    }

    private static void type(KitScreen s,String text) {
        for(int ch:text.toCharArray()) {
            s.keyPressed(new KeyInput(Character.toUpperCase(ch),0,0));
            if(!s.charTyped(new CharInput(ch,0))) throw new AssertionError("search input "+text);
        }
    }

    private static void click(KitScreen s,int x,int y) {
        check(s.mouseClicked(new Click(x,y,new MouseInput(0,0)),false),"click "+x+"/"+y);
    }

    static Remote remote(World world,int id,String name,int chunk) throws Exception {
        Remote r=alloc(Remote.class);
        r.setId(id);r.setUuid(new UUID(1,id));r.profile=new GameProfile(r.getUuid(),name);
        r.chunk=new ChunkPos(chunk,0); r.head=r.hand=ItemStack.EMPTY;
        field(Entity.class,"world").set(r,world);
        world.entities.put(id,r);
        return r;
    }

    private static final class Client extends MinecraftClient {
        private Client(){super(null);}
        @Override public boolean isWindowFocused(){return true;}
        ClientPlayNetworkHandler handler;
        @Override public ClientPlayNetworkHandler getNetworkHandler(){return handler;}
        @Override public void setScreen(Screen s){currentScreen=s;}
    }
    private static final class Options extends GameOptions {
        private Options(){super(null,null);}
        @Override public int getClampedViewDistance(){return 8;}
    }
    private static final class World extends ClientWorld {
        List<AbstractClientPlayerEntity> roster;
        Map<Integer,Entity> entities;
        private World(){super(null,null,null,null,0,0,null,false,0,0);}
        boolean blockLookups;
        @Override public List<AbstractClientPlayerEntity> getPlayers(){
            if(blockLookups) throw new AssertionError("disabled player scan");
            return roster;
        }
        @Override public Entity getEntityById(int id){
            if(blockLookups) throw new AssertionError("disabled entity lookup");
            return entities.get(id);
        }
    }
    private static final class Local extends ClientPlayerEntity {
        private Local(){super(null,null,null,null,null,null,false);}
        @Override public ChunkPos getChunkPos(){return new ChunkPos(0,0);}
        @Override public float distanceTo(Entity other){return 6;}
        @Override public double squaredDistanceTo(Entity other){return 36;}
    }
    private static final class Remote extends OtherClientPlayerEntity {
        GameProfile profile;
        ChunkPos chunk;
        ItemStack head,hand;
        boolean eating;
        private Remote(){super(null,null);}
        @Override public boolean isSpectator(){return false;}
        @Override public GameProfile getGameProfile(){return profile;}
        @Override public Text getDisplayName(){return Text.literal(profile.name().equals("Bryn")?"SkyFire":profile.name());}
        @Override public SkinTextures getSkin(){return DefaultSkinHelper.getSteve();}
        @Override public boolean shouldRender(double d){return true;}
        @Override public ChunkPos getChunkPos(){return chunk;}
        @Override public ItemStack getEquippedStack(EquipmentSlot slot) {
            return slot==EquipmentSlot.HEAD?head:slot==EquipmentSlot.MAINHAND?hand:ItemStack.EMPTY;
        }
        @Override public boolean isUsingItem(){return eating;}
        @Override public ItemStack getActiveItem(){return hand;}
        @Override public Hand getActiveHand(){return Hand.MAIN_HAND;}
        @Override public int getItemUseTime(){return 31;}
    }
    private static final class Pearl extends EnderPearlEntity {
        Entity owner;
        private Pearl(){super(null,null);}
        @Override public Entity getOwner(){return owner;}
    }
    private static final class Splash extends SplashPotionEntity {
        Entity owner;
        ItemStack stack;
        private Splash(){super(null,null);}
        @Override public Entity getOwner(){return owner;}
        @Override public ItemStack getStack(){return stack;}
    }
    private static final class Font extends TextRenderer {
        private Font(){super(null);}
        @Override public int getWidth(String text){return text.length()*6;}
        @Override public int getWidth(OrderedText text){
            int[] size={0};
            text.accept((i,style,ch)->{size[0]+=6;return true;});
            return size[0];
        }
        @Override public String trimToWidth(String s,int width,boolean backwards){
            return backwards?s.substring(Math.max(0,s.length()-width/6)):trimToWidth(s,width);
        }
        @Override public String trimToWidth(String s,int width){return s.substring(0,Math.min(s.length(),Math.max(0,width/6)));}
    }
    private static final class RecordingUi extends Ui {
        @Override void text(DrawContext c,String text,int x,int y,int color,boolean bold) {
            var canvas=(Canvas)c;
            if(x<0 || y<0 || x+width(text,bold)>canvas.width || y+8>canvas.height)
                throw new AssertionError("Offscreen text "+text+" "+x+" "+y);
            canvas.labels.add(text);
            if(text.equals("Observed hotbar")) canvas.expectSlots=true;
            super.text(c,text,x,y,color,bold);
        }

        @Override void box(DrawContext c,int x,int y,int w,int h,int radius,int color) {
            var canvas=(Canvas)c;
            if(canvas.expectSlots && canvas.bar<9 && w>=15 && h>=16 && w<54) {
                if(canvas.bar>0 && x<canvas.lastSlotEnd) throw new AssertionError("overlapping slots");
                if(color==0xFF176FFF) canvas.selectedX=canvas.bar;
                canvas.lastSlotEnd=x+w;
                canvas.bar++;
            }
            super.box(c,x,y,w,h,radius,color);
        }
    }

    private static final class Canvas extends DrawContext {
        List<String> labels;
        List<Text> tooltip;
        int heads,width,height,bar,selectedX,lastSlotEnd,atlasQuads;
        boolean expectSlots;
        org.joml.Matrix3x2fStack matrices;
        List<Item> items;
        @Override public org.joml.Matrix3x2fStack getMatrices(){return matrices;}
        @Override public void drawItemWithoutEntity(ItemStack s,int x,int y){
            if(matrices.m20()+x*matrices.m00()<0 || matrices.m20()+(x+16)*matrices.m00()>width
                || matrices.m21()+y*matrices.m11()<0 || matrices.m21()+(y+16)*matrices.m11()>height)
                throw new AssertionError("offscreen item");
            items.add(s.getItem());
        }
        private Canvas(){super(null,null,0,0);}
        void render(KitScreen s) {
            labels.clear(); tooltip=null; heads=0; width=s.width;height=s.height;
            expectSlots=false;lastSlotEnd=atlasQuads=bar=0;selectedX=-100;items=new ArrayList<>();matrices=new org.joml.Matrix3x2fStack(16);
            s.render(this,0,0,0);
        }
        @Override public void drawText(TextRenderer r,String label,int x,int y,int c,boolean shadow){
            if (x<0 || y<0 || x+r.getWidth(label)>width || y+8>height) throw new AssertionError("Offscreen "+label);
            labels.add(label);
        }
        @Override public void drawItem(ItemStack stack,int x,int y){}
        @Override public void drawText(TextRenderer r,OrderedText text,int x,int y,int c,boolean shadow){}
        @Override public void drawSelection(int x1,int y1,int x2,int y2,boolean inverted){}
        @Override public void drawTooltip(TextRenderer r,List<Text> lines,int x,int y){tooltip=lines;}
        @Override public void fill(int a,int b,int x,int y,int color){}
        @Override public void drawStrokedRectangle(int a,int b,int x,int y,int color){}
        @Override public void drawTexture(RenderPipeline p,Identifier t,int a,int b,float u,float v,int d,int e,int f,int g,int h,int i,int j){
            if(t.getNamespace().equals("kitwatch")) {
                atlasQuads++;
                if(u<0 || v<0 || u+f>h || v+g>i || d<=0 || e<=0 || (j>>>24)==0)
                    throw new AssertionError("invalid UI mask "+t);
            } else heads++;
        }
    }

    private static Method hook(Class<?> type,String name) {
        var m=Arrays.stream(type.getDeclaredMethods()).filter(x->x.getName().contains("kitwatch$"+name)).findFirst().orElseThrow();
        m.setAccessible(true);return m;
    }
    static Field field(Class<?> type,String name) throws Exception {
        Field f=type.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static <T> T alloc(Class<T> type)throws Exception {
        return type.cast(((Unsafe)field(Unsafe.class,"theUnsafe").get(null)).allocateInstance(type));
    }
}
