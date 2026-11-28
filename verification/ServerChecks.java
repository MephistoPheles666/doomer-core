package checks;

import com.mojang.authlib.GameProfile;
import hu.samuel.doomercore.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class ServerChecks implements ModInitializer {
    private int ticks;
    static volatile boolean finished;
    private static int checks;
    public void onInitialize() {
        if (!Boolean.getBoolean("doomer.serverChecks")) return;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks != 5) return;
            try { run(server); System.out.println("DOOMER SERVER CHECKS PASSED: " + checks); }
            catch (Throwable e) { e.printStackTrace(); System.out.println("DOOMER SERVER CHECKS FAILED"); }
            finally { finished = true; if (server.isDedicatedServer()) server.halt(false); }
        });
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++; System.out.println("PASS: " + message);
    }
    private static ServerPlayer player(MinecraftServer server, ServerLevel level) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "DoomerTest");
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false));
        player.setPos(8.5, 100, 8.5);
        return player;
    }
    private static void ticks(ServerPlayer p, int count) { for(int i=0;i<count;i++)DoomerCore.tickPlayer(p); }
    private static boolean stub(ItemStack stack, int smoked) {
        return stack.is(DoomerCore.CIGARETTE) && stack.getDamageValue()==smoked && stack.getCount()==1;
    }
    private static boolean lightFresh(ServerPlayer p) {
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
        DoomerCore.session(p).lastLight=Long.MIN_VALUE;
        return DoomerCore.light(p);
    }

    private static void relightChecks(MinecraftServer server, ServerLevel source) {
        ServerPlayer p=player(server,source);
        Session s=DoomerCore.session(p);
        lightFresh(p);
        ticks(p,5999);
        check(p.getOffhandItem().is(DoomerCore.LIT_CIGARETTE) && p.getOffhandItem().getDamageValue()==5999 && s.remaining==1,
                "the cigarette burns in step with the effect");
        ticks(p,1);
        check(p.getOffhandItem().isEmpty() && s.remaining==0 && p.level()==source,"a lit cigarette burns out after exactly 6000 ticks");
        ticks(p,201);

        lightFresh(p);
        ticks(p,3000);
        ItemStack held=p.getOffhandItem();
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.getInventory().setItem(10,held);
        ticks(p,1);
        ItemStack half=p.getInventory().getItem(10);
        check(stub(half,3000) && half.getMaxStackSize()==1 && p.level()==source,"taking the cigarette away puts it out and keeps the unsmoked half");
        ticks(p,400);
        half.getItem().inventoryTick(half,source,p,null);
        check(stub(p.getInventory().getItem(10),3000),"an extinguished cigarette does not keep burning");
        check(!ItemStack.isSameItemSameComponents(half,new ItemStack(DoomerCore.CIGARETTE)),"partly smoked cigarettes never merge with fresh ones");
        var ops=source.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        ItemStack reloaded=ItemStack.CODEC.parse(ops,ItemStack.CODEC.encodeStart(ops,half).getOrThrow()).getOrThrow();
        check(stub(reloaded,3000),"the smoked amount survives saving");

        p.getInventory().setItem(10,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,half);
        check(DoomerCore.light(p),"a put-out cigarette can be lit again right away");
        check(s.remaining==3000 && p.getEffect(DoomerCore.DOOMER).getDuration()==3000,"relighting grants only the unsmoked time");
        check(p.getOffhandItem().getDamageValue()==3000 && LitCigaretteItem.smokeTime(p.getOffhandItem())==0,"relighting restarts the smoking animation");
        ticks(p,200);
        check(MirrorWorld.isShadow(p.level()) && LitCigaretteItem.smokeTime(p.getOffhandItem())==200,"a relit cigarette enters the reflection");
        ItemStack litCopy=ItemStack.CODEC.parse(ops,ItemStack.CODEC.encodeStart(ops,p.getOffhandItem()).getOrThrow()).getOrThrow();
        check(LitCigaretteItem.smokeTime(litCopy)==200,"the ignition point survives saving");
        ItemStack milk=new ItemStack(Items.MILK_BUCKET);
        milk.get(net.minecraft.core.component.DataComponents.CONSUMABLE).onConsume((ServerLevel)p.level(),p,milk);
        check(stub(p.getOffhandItem(),3200) && p.level()==source,"milk puts the offhand cigarette out");
        check(DoomerCore.light(p) && s.remaining==2800,"it can be relit after milk during the fade");
        ticks(p,2800);
        check(p.getOffhandItem().isEmpty() && s.remaining==0 && p.level()==source,"a relit cigarette burns out after only its remaining time");
        ticks(p,201);

        lightFresh(p);ticks(p,100);
        ItemStack main=p.getMainHandItem(), off=p.getOffhandItem();
        p.setItemInHand(InteractionHand.MAIN_HAND,off);p.setItemInHand(InteractionHand.OFF_HAND,main);
        ticks(p,1);
        check(stub(p.getMainHandItem(),100),"swapping hands puts the cigarette out");

        lightFresh(p);ticks(p,100);
        held=p.getOffhandItem();p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.containerMenu.setCarried(held);
        ticks(p,1);
        // Leaving the reflection may hand the cursor item back to the inventory.
        check((stub(p.containerMenu.getCarried(),100) || p.getInventory().contains(stack->stub(stack,100)))
                && !p.containerMenu.getCarried().is(DoomerCore.LIT_CIGARETTE) && p.getInventory().countItem(DoomerCore.LIT_CIGARETTE)==0,
                "a cigarette held by the inventory cursor goes out");
        p.containerMenu.setCarried(ItemStack.EMPTY);

        ItemStack dropped=new ItemStack(DoomerCore.LIT_CIGARETTE);dropped.setDamageValue(900);
        var entity=new net.minecraft.world.entity.item.ItemEntity(source,8.5,101,8.5,dropped);
        source.addFreshEntity(entity);
        check(stub(entity.getItem(),900),"a dropped cigarette goes out");
        entity.discard();

        ItemStack legacy=new ItemStack(DoomerCore.LIT_CIGARETTE);legacy.setDamageValue(1200);
        p.getInventory().setItem(11,legacy);ticks(p,1);
        check(stub(p.getInventory().getItem(11),1200),"a stuck lit cigarette from an older version is recovered");

        ItemStack tail=new ItemStack(DoomerCore.LIT_CIGARETTE);tail.setDamageValue(5990);
        check(LitCigaretteItem.extinguish(tail).isEmpty(),"a finished butt is used up");

        p.getInventory().clearContent();
        lightFresh(p);
        ItemStack worn=new ItemStack(DoomerCore.LIT_CIGARETTE);worn.setDamageValue(5000);
        p.getInventory().setItem(9,LitCigaretteItem.extinguish(worn));
        p.getInventory().setItem(12,new ItemStack(DoomerCore.CIGARETTE));
        s.lastLight=Long.MIN_VALUE;
        check(DoomerCore.light(p) && s.remaining==12000 && stub(p.getInventory().getItem(9),5000),"lighting another cigarette prefers the fullest spare");
        DoomerCore.cancel(p);
        check(p.getOffhandItem().is(DoomerCore.CIGARETTE) && s.remaining==0,"cancelling always leaves the cigarette unlit");
    }

    public static void run(MinecraftServer server) throws Exception {
        ServerLevel source=server.overworld(), shadow=server.getLevel(MirrorWorld.OVERWORLD);
        check(shadow!=null && server.getLevel(MirrorWorld.NETHER)!=null && server.getLevel(MirrorWorld.END)!=null, "three real reflection dimensions exist");
        check(source.getWeatherData()!=shadow.getWeatherData(),"reflection weather has independent saved data");
        source.getWeatherData().setRaining(false);source.getWeatherData().setClearWeatherTime(6000);
        MirrorWorld.tick(server);
        check(!source.getWeatherData().isRaining() && source.getWeatherData().getClearWeatherTime()==6000
                && shadow.getWeatherData().isRaining(),"reflection snowfall does not change real-world weather");
        var registry=server.registryAccess().lookupOrThrow(Registries.BIOME);
        Holder<Biome> desert=registry.getOrThrow(ResourceKey.create(Registries.BIOME,DoomerCore.id("frozen/desert")));
        check(desert.value().getBaseTemperature()<0 && desert.value().hasPrecipitation(), "desert has a genuinely frozen biome variant");

        BlockPos ground=new BlockPos(8,99,8), chestPos=ground.offset(2,1,0);
        source.setChunkForced(0,0,true);
        source.getChunk(0,0);
        for(int x=1;x<15;x++)for(int z=1;z<15;z++)source.setBlock(new BlockPos(x,99,z),Blocks.STONE.defaultBlockState(),3);
        source.setBlock(chestPos,Blocks.CHEST.defaultBlockState(),3);
        ((ChestBlockEntity)source.getBlockEntity(chestPos)).setItem(0,new ItemStack(Items.DIAMOND,3));
        source.setBlock(ground.offset(0,0,2),Blocks.WATER.defaultBlockState(),3);
        shadow.getChunk(0,0);
        check(shadow.getBlockState(ground).is(Blocks.STONE),"reflection copies existing terrain at identical coordinates");
        check(shadow.getBlockState(ground.above()).is(Blocks.SNOW),"reflection places real harvestable snow layers");
        check(shadow.getBlockState(ground.offset(0,0,2)).is(Blocks.ICE),"reflection freezes exposed water");
        check(shadow.getBiome(ground).value().getBaseTemperature()<0,"copied chunk uses frozen biome palette");
        check(((ChestBlockEntity)shadow.getBlockEntity(chestPos)).getItem(0).getCount()==3,"block entity contents survive mirroring");
        shadow.destroyBlock(ground.above(),false);
        check(source.getBlockState(ground.above()).isAir(),"snow harvesting does not modify the source world");
        check(!shadow.getBlockState(ground.above()).is(Blocks.SNOW),"snow is removable terrain");
        MirrorWorld.onLoad(shadow,shadow.getChunk(0,0));
        check(!shadow.getBlockState(ground.above()).is(Blocks.SNOW),"loading a mirrored chunk preserves its edits");

        ServerPlayer player=player(server,source);
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE,3));
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        check(DoomerCore.light(player),"offhand cigarette can be lit with flint and steel");
        check(player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE),"lighting replaces exactly one cigarette");
        check(player.getInventory().countItem(DoomerCore.CIGARETTE)==2,"remaining cigarettes are preserved");
        check(player.getMainHandItem().getDamageValue()==1,"lighting consumes flint and steel durability");
        Session session=DoomerCore.session(player);
        check(session.remaining==6000 && player.hasEffect(DoomerCore.DOOMER),"five minute status effect starts on ignition");
        check(!DoomerCore.light(player),"duplicate lighting requests cannot extend the effect");
        for(int i=0;i<140;i++)DoomerCore.tickPlayer(player);
        check(player.level()==shadow && player.position().equals(new Vec3(8.5,100,8.5)),"entry keeps the exact position");
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        new ItemStack(DoomerCore.BEER).finishUsingItem(shadow,player);
        check(session.remaining==11860,"beer extends the active timer by exactly five minutes");
        TagValueOutput out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,source.registryAccess());
        session.save(out); Session restored=new Session();
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,source.registryAccess(),out.buildResult()));
        check(restored.remaining==session.remaining && restored.inside && restored.origin.equals(Level.OVERWORLD),"session timers and origin survive save and reload");
        session.remaining=1;
        DoomerCore.tickPlayer(player);
        check(session.fadeOut==1 && player.level()==source,"expiry returns to reality before the visual and music fade starts");
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        check(player.level()==source && player.position().equals(new Vec3(8.5,100,8.5)),"return keeps the final coordinates");
        check(player.getMainHandItem().is(Items.DIAMOND_PICKAXE),"active hand selection survives both transitions");
        check(!player.hasEffect(DoomerCore.DOOMER),"effect ends after return");
        int before=session.remaining;
        new ItemStack(DoomerCore.BEER).finishUsingItem(source,player);
        check(session.remaining==before,"beer alone does not start a reflection");
        relightChecks(server,source);
        TobaccoChecks.run(server,player(server,source),ServerChecks::check);
        BoozeChecks.run(server,()->player(server,source),ServerChecks::check);
        LinkChecks.run(server,player(server,source),player(server,server.getLevel(MirrorWorld.OVERWORLD)),ServerChecks::check);
        ResidentChecks.run(server,()->player(server,source),ServerChecks::check);
        LocateChecks.run(server,()->player(server,source),ServerChecks::check);
        SnowCapChecks.run(server,()->player(server,source),ServerChecks::check);
        HarvestChecks.run(server,()->player(server,source),ServerChecks::check);
        MeltChecks.run(server,ServerChecks::check);
        UnderSnowChecks.run(server,()->player(server,source),ServerChecks::check);

        ServerPlayer neutralPlayer=player(server,shadow);
        Zombie zombie=new Zombie(shadow); zombie.setPos(12,100,12);
        zombie.setTarget(neutralPlayer);
        check(zombie.getTarget()==null,"unprovoked zombies cannot acquire a player target");
        check(Neutrality.protect(neutralPlayer,zombie.damageSources().mobAttack(zombie)),"unprovoked contact and projectile damage is blocked");
        zombie.hurtServer(shadow,zombie.damageSources().playerAttack(neutralPlayer),1);
        zombie.setTarget(neutralPlayer);
        check(zombie.getTarget()==neutralPlayer && !Neutrality.protect(neutralPlayer,zombie.damageSources().mobAttack(zombie)),"struck mobs can retaliate");
        zombie.setLastHurtByMob(null);
        check(Neutrality.canRetaliate(zombie,neutralPlayer),"provocation persists after the short vanilla damage memory expires");
        var piglin=new net.minecraft.world.entity.monster.piglin.Piglin(EntityTypes.PIGLIN,shadow);
        piglin.setPos(12,100,12);
        piglin.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET,neutralPlayer);
        check(piglin.getTarget()==null && piglin.getTargetUnchecked()==null,"brain-controlled hostile mobs also remain neutral");
        var ai=Mob.class.getDeclaredMethod("serverAiStep");ai.setAccessible(true);ai.invoke(piglin);
        check(!piglin.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET),"neutrality clears active brain attack goals");

        // Removing the cigarette ends the real dimension session on the next tick.
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
        session.lastLight=Long.MIN_VALUE;
        check(DoomerCore.light(player),"a new cigarette starts a fresh session");
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        DoomerCore.tickPlayer(player);
        check(player.level()==source && session.remaining==0 && !player.hasEffect(DoomerCore.DOOMER),"removing the cigarette immediately returns to reality and clears the timer");
        check(session.fadeOut>0,"cancellation preserves a smooth visual and music fade");
        check(player.position().equals(new Vec3(8.5,100,8.5)),"offhand cancellation preserves current coordinates");
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
        session.lastLight=Long.MIN_VALUE;DoomerCore.light(player);
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        ItemStack milk=new ItemStack(Items.MILK_BUCKET);
        milk.get(net.minecraft.core.component.DataComponents.CONSUMABLE).onConsume(shadow,player,milk);
        check(player.level()==source && session.remaining==0 && !player.hasEffect(DoomerCore.DOOMER),"vanilla milk clears the actual dimension session immediately");
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        check(player.level()==source && session.remaining==0,"a lit cigarette does not reactivate a milk-cleared session");
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
        session.lastLight=Long.MIN_VALUE;DoomerCore.light(player);
        player.getInventory().add(new ItemStack(DoomerCore.CIGARETTE,2));
        session.lastLight=Long.MIN_VALUE;
        int duration=session.remaining, fresh=player.getInventory().countItem(DoomerCore.CIGARETTE);
        check(DoomerCore.light(player) && session.remaining==duration+6000,"the rebindable lighting action can light another cigarette without removing the first");
        check(player.getInventory().countItem(DoomerCore.CIGARETTE)==fresh-1,"relighting consumes exactly one inventory cigarette");
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        new ItemStack(DoomerCore.BEER).finishUsingItem(shadow,player);
        ItemStack burning=player.getOffhandItem();burning.setDamageValue(5999);
        DoomerCore.tickPlayer(player);
        check(session.remaining>6000 && player.level()==shadow && session.cigaretteExhausted,"natural burnout preserves earned beer and cigarette extensions");
        DoomerCore.cancel(player);
        check(session.remaining==0 && player.level()==source,"cancellation clears stacked extensions");

        BlockPos standPos=new BlockPos(8,103,8);
        source.setBlock(standPos,Blocks.BREWING_STAND.defaultBlockState(),3);
        BrewingStandBlockEntity stand=(BrewingStandBlockEntity)source.getBlockEntity(standPos);
        stand.setItem(0,PotionContents.createItemStack(Items.POTION,Potions.WATER));
        stand.setItem(1,PotionContents.createItemStack(Items.POTION,Potions.WATER));
        stand.setItem(2,PotionContents.createItemStack(Items.POTION,Potions.AWKWARD));
        stand.setItem(3,new ItemStack(DoomerCore.BARLEY,2));
        for(int i=0;i<450;i++)BrewingStandBlockEntity.serverTick(source,standPos,source.getBlockState(standPos),stand);
        check(stand.getItem(0).is(Items.POTION)&&stand.getItem(3).getCount()==2,"beer does not brew without wood to burn");
        stand.setItem(4,new ItemStack(Items.OAK_LOG,2));
        for(int i=0;i<401;i++)BrewingStandBlockEntity.serverTick(source,standPos,source.getBlockState(standPos),stand);
        check(stand.getItem(0).is(DoomerCore.BEER)&&stand.getItem(1).is(DoomerCore.BEER),"barley and water brew beer without blaze powder");
        check(stand.getItem(4).getCount()==1,"each beer batch burns exactly one piece of wood");
        check(stand.getItem(2).is(Items.POTION)&&stand.getItem(3).getCount()==1,"brewing leaves non-water potions intact and consumes one barley");

        var table=server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,net.minecraft.resources.Identifier.withDefaultNamespace("chests/simple_dungeon")));
        var params=new LootParams.Builder(source).withParameter(LootContextParams.ORIGIN,new Vec3(0,100,0)).create(LootContextParamSets.CHEST);
        int tobacco=0,seeds=0,vanilla=0;
        for(int i=0;i<200;i++)for(ItemStack item:table.getRandomItems(params,(long)i)) {
            if(item.is(DoomerCore.TOBACCO))tobacco+=item.getCount();
            else if(item.is(DoomerCore.BARLEY_SEEDS))seeds+=item.getCount();
            else vanilla++;
        }
        check(tobacco>0&&seeds>0&&vanilla>0,"chest loot adds tobacco and barley seeds while retaining vanilla loot");
        check(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,DoomerCore.id("cigarette"))).isPresent(),"cigarette crafting recipe is registered");
        check(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,DoomerCore.id("brewing/beer"))).isPresent(),"beer brewing recipe is registered");
        checkPortals(server);
    }

    public static void frame(ServerLevel level, BlockPos base) {
        for (int x=0;x<4;x++) for(int y=0;y<5;y++) level.setBlock(base.offset(x,y,0),
                x==0||x==3||y==0||y==4 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(),3);
    }

    public static void ignite(ServerPlayer player, BlockPos base) {
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        var hit=new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(base.offset(1,0,0)),Direction.UP,base.offset(1,0,0),false);
        player.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player,InteractionHand.MAIN_HAND,hit));
    }

    public static void room(ServerLevel level, int ground, int roof) {
        for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
            level.setBlock(new BlockPos(x,ground,z),Blocks.NETHERRACK.defaultBlockState(),3);
            for(int y=ground+1;y<roof;y++)level.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),3);
            level.setBlock(new BlockPos(x,roof,z),Blocks.NETHERRACK.defaultBlockState(),3);
        }
    }

    public static void endFrame(ServerPlayer player, BlockPos center) {
        ServerLevel level=player.level();
        for(int i=-1;i<=1;i++) {
            level.setBlock(center.offset(i,0,-2),Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING,Direction.SOUTH).setValue(EndPortalFrameBlock.HAS_EYE,i!=0),3);
            level.setBlock(center.offset(i,0,2),Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING,Direction.NORTH).setValue(EndPortalFrameBlock.HAS_EYE,true),3);
            level.setBlock(center.offset(-2,0,i),Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING,Direction.EAST).setValue(EndPortalFrameBlock.HAS_EYE,true),3);
            level.setBlock(center.offset(2,0,i),Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING,Direction.WEST).setValue(EndPortalFrameBlock.HAS_EYE,true),3);
        }
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setBlock(center.offset(x,0,z),Blocks.AIR.defaultBlockState(),3);
        BlockPos last=center.offset(0,0,-2);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.ENDER_EYE));
        player.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player,InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(last),Direction.UP,last,false)));
    }

    private static void trackEntities(ServerLevel level,ChunkPos chunk) throws Exception {
        var field=ServerLevel.class.getDeclaredField("entityManager");field.setAccessible(true);
        ((net.minecraft.world.level.entity.PersistentEntitySectionManager<?>)field.get(level))
                .updateChunkStatus(chunk,net.minecraft.server.level.FullChunkStatus.ENTITY_TICKING);
    }

    private static void checkPortals(MinecraftServer server) throws Exception {
        ServerLevel source=server.overworld(), shadow=server.getLevel(MirrorWorld.OVERWORLD);
        ServerLevel nether=server.getLevel(Level.NETHER), coldNether=server.getLevel(MirrorWorld.NETHER);
        ServerLevel coldEnd=server.getLevel(MirrorWorld.END);
        check(coldNether.dimensionType().coordinateScale()==8 && coldNether.dimensionType().hasCeiling(),"cold Nether retains the vanilla scale and ceiling");
        check(coldNether.dimensionType().ambientLight()>=.35F,"cold Nether has navigable ambient lighting");
        check(coldNether.canHaveWeather() && coldEnd.canHaveWeather(),"both cold realms support permanent weather");
        check(coldEnd.getDragonFight()!=null,"the cold End retains its own dragon fight");
        ServerLevel nativeEnd=server.getLevel(Level.END);
        nativeEnd.setChunkForced(20,20,true);nativeEnd.getChunk(20,20);
        trackEntities(nativeEnd,new ChunkPos(20,20));
        for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
            nativeEnd.setBlock(new BlockPos(320+x,80,320+z),Blocks.END_STONE.defaultBlockState(),3);
            for(int y=81;y<85;y++)nativeEnd.setBlock(new BlockPos(320+x,y,320+z),Blocks.AIR.defaultBlockState(),3);
        }
        net.minecraft.world.level.levelgen.feature.EndPlatformFeature.createEndPlatform(nativeEnd,ServerLevel.END_SPAWN_POINT.below(),false);
        var crystal=new net.minecraft.world.entity.boss.enderdragon.EndCrystal(EntityTypes.END_CRYSTAL,nativeEnd);
        crystal.setPos(328.5,81,328.5);nativeEnd.addFreshEntity(crystal);
        coldEnd.setChunkForced(20,20,true);coldEnd.getChunk(20,20);
        trackEntities(coldEnd,new ChunkPos(20,20));int icy=0,snowy=0;
        for(int x=0;x<16;x++)for(int z=0;z<16;z++) {
            if(coldEnd.getBlockState(new BlockPos(320+x,80,320+z)).is(Blocks.PACKED_ICE))icy++;
            if(coldEnd.getBlockState(new BlockPos(320+x,81,320+z)).is(Blocks.SNOW))snowy++;
        }
        check(icy>0 && snowy>0,"the cold End has both real ice patches and harvestable snow");
        crystal.discard();
        nativeEnd.setChunkForced(20,20,false);
        coldEnd.setChunkForced(20,20,false);
        nether.getChunk(0,0);room(nether,99,107);
        BlockPos lava=new BlockPos(7,100,7),floor=new BlockPos(4,100,4);
        nether.setBlock(lava,Blocks.LAVA.defaultBlockState(),3);
        BlockPos nframe=new BlockPos(0,99,1);frame(nether,nframe);
        // A portal copied from an existing world must also acquire its POI records.
        ServerPlayer nativePlayer=player(server,nether);ignite(nativePlayer,nframe);
        coldNether.getChunk(0,0);
        check(coldNether.getBlockState(lava).is(Blocks.PACKED_ICE) && nether.getBlockState(lava).is(Blocks.LAVA),"Nether lava becomes actual ice without changing the original lava");
        check(coldNether.getBlockState(floor).is(Blocks.SNOW) && !coldNether.canSeeSky(floor),"real harvestable snow covers the Nether floor underneath its ceiling");
        check(coldNether.getPoiManager().existsAtPosition(net.minecraft.world.entity.ai.village.poi.PoiTypes.NETHER_PORTAL,nframe.offset(1,1,0)),"copied Nether portals are indexed for vanilla portal linking");
        coldNether.destroyBlock(floor,false);
        MirrorWorld.onLoad(coldNether,coldNether.getChunk(0,0));
        check(coldNether.getBlockState(floor).isAir(),"harvested cavern snow stays removed after chunk reload");

        BlockPos originFrame=new BlockPos(8,99,12);frame(shadow,originFrame);
        ServerPlayer player=player(server,source);
        player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(DoomerCore.CIGARETTE));
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));DoomerCore.light(player);
        for(int i=0;i<200;i++)DoomerCore.tickPlayer(player);
        ignite(player,originFrame);
        check(shadow.getBlockState(originFrame.offset(1,1,0)).is(Blocks.NETHER_PORTAL),"flint and steel activates a genuine portal in the cold Overworld");
        var portal=(NetherPortalBlock)Blocks.NETHER_PORTAL;
        var intoNether=portal.getPortalDestination(shadow,player,originFrame.offset(1,1,0));
        check(intoNether!=null && intoNether.newLevel()==coldNether,"a cold Overworld portal resolves directly to the cold Nether");
        check(Math.abs(intoNether.position().x-player.getX()/8)<4 && Math.abs(intoNether.position().z-player.getZ()/8)<4,"Nether portals use the vanilla eight-to-one coordinate ratio");
        int remaining=DoomerCore.session(player).remaining;
        player.teleport(intoNether);
        check(player.level()==coldNether && DoomerCore.session(player).origin.equals(Level.NETHER),"portal travel updates the return counterpart to the Nether");
        check(DoomerCore.session(player).remaining==remaining,"portal travel keeps the cigarette effect timer");
        BlockPos newFrame=new BlockPos(8,99,12);frame(coldNether,newFrame);ignite(player,newFrame);
        check(coldNether.getBlockState(newFrame.offset(1,1,0)).is(Blocks.NETHER_PORTAL),"flint and steel also activates portals in the cold Nether");
        var intoOverworld=portal.getPortalDestination(coldNether,player,nframe.offset(1,1,0));
        check(intoOverworld!=null && intoOverworld.newLevel()==shadow,"a cold Nether portal returns to the cold Overworld");
        player.teleport(intoOverworld);
        endFrame(player,new BlockPos(12,100,8));
        check(shadow.getBlockState(new BlockPos(12,100,8)).is(Blocks.END_PORTAL),"the final Eye of Ender activates a real End portal in the cold Overworld");
        var intoEnd=((EndPortalBlock)Blocks.END_PORTAL).getPortalDestination(shadow,player,new BlockPos(8,100,8));
        check(intoEnd!=null && intoEnd.newLevel()==coldEnd,"an End portal resolves directly to the cold End");
        player.teleport(intoEnd);
        check(DoomerCore.session(player).origin.equals(Level.END) && player.level()==coldEnd,"the cold End becomes the current return counterpart");
        check(coldEnd.getBlockState(ServerLevel.END_SPAWN_POINT.below(2)).is(Blocks.OBSIDIAN),"End entry creates the vanilla obsidian arrival platform");
        check(coldEnd.getBiome(player.blockPosition()).value().getBaseTemperature()<0,"the End uses a genuinely frozen biome");
        BlockPos gatewayPos=new BlockPos(100,60,0);
        coldEnd.setBlock(gatewayPos,Blocks.END_GATEWAY.defaultBlockState(),3);
        var gateway=(TheEndGatewayBlockEntity)coldEnd.getBlockEntity(gatewayPos);
        Vec3 gatewayExit=gateway.getPortalPosition(coldEnd,gatewayPos);
        check(gatewayExit!=null && gatewayExit.horizontalDistance()>768,"an unlinked End gateway generates a valid outer-island exit in the cold End");
        var gatewayTrip=((EndGatewayBlock)Blocks.END_GATEWAY).getPortalDestination(coldEnd,player,gatewayPos);
        check(gatewayTrip!=null && gatewayTrip.newLevel()==coldEnd,"End gateways retain the cold realm while travelling to outer islands");
        player.teleport(gatewayTrip);
        var outEnd=((EndPortalBlock)Blocks.END_PORTAL).getPortalDestination(coldEnd,player,BlockPos.ZERO);
        check(outEnd!=null && outEnd.newLevel()==shadow,"the End exit portal returns to the cold respawn world");
        player.teleport(outEnd);

        // Expiry must return from the current realm, never the ignition realm.
        player.teleport(intoNether);
        Vec3 position=player.position();Session session=DoomerCore.session(player);
        session.remaining=1;DoomerCore.tickPlayer(player);
        check(player.level()==nether && player.position().equals(position),"expiry in the Nether returns to the normal Nether at the same coordinates");
        check(session.fadeOut==1 && session.strength()==1,"the return keeps the full filter until arrival in the normal realm");
        for(int i=0;i<100;i++)DoomerCore.tickPlayer(player);
        check(Math.abs(session.strength()-.5F)<.01F,"the image fade is halfway through after five seconds in reality");
        for(int i=0;i<100;i++)DoomerCore.tickPlayer(player);
        check(session.fadeOut==0 && session.strength()==0,"the return fade completes after ten seconds in reality");

        coldNether.setBlock(lava,Blocks.LAVA.defaultBlockState(),3);
        var fluid=coldNether.getFluidState(lava);
        ((net.minecraft.world.level.material.FlowingFluid)fluid.getType()).tick(coldNether,lava,coldNether.getBlockState(lava),fluid);
        check(coldNether.getBlockState(lava).is(Blocks.PACKED_ICE),"new lava freezes instead of flowing in a cold realm");

        // A reflection chunk saved by an older version: frozen lava, a block reality does not have, a copied creature.
        nether.setBlock(lava,Blocks.LAVA.defaultBlockState(),3);
        coldNether.setBlock(lava,Blocks.PACKED_ICE.defaultBlockState(),3);
        BlockPos stale=new BlockPos(5,100,5);coldNether.setBlock(stale,Blocks.DIAMOND_BLOCK.defaultBlockState(),3);
        BlockPos oldHighBuild=new BlockPos(5,280,5);coldNether.setBlock(oldHighBuild,Blocks.CHEST.defaultBlockState(),3);
        ((ChestBlockEntity)coldNether.getBlockEntity(oldHighBuild)).setItem(0,new ItemStack(Items.EMERALD,2));
        var faithful=coldNether.getDataStorage().computeIfAbsent(MirrorWorld.ChunkSet.FAITHFUL);
        faithful.remove(new ChunkPos(0,0).pack());
        MirrorWorld.onLoad(coldNether,coldNether.getChunk(0,0));
        check(coldNether.getBlockState(lava).is(Blocks.PACKED_ICE) && !coldNether.getBlockState(stale).is(Blocks.DIAMOND_BLOCK) && !nether.getBlockState(stale).is(Blocks.DIAMOND_BLOCK),
                "older reflections are rebuilt block for block from reality");
        check(coldNether.getBlockEntity(oldHighBuild) instanceof ChestBlockEntity high && high.getItem(0).getCount()==2,
                "whatever stands above the real Nether's build range is kept");
    }
}
