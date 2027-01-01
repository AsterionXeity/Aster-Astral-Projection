"""Regenerates the 1.20.1 (Forge 47) sources that are mechanically derived from the NeoForge 1.21.1 ones.

Hand-written for 1.20.1 and left alone: AstralProjection, AstralEntities, AstralNetwork, client/AstralProjectionClient,
client/TintedConsumer, client/NoopConsumer, client/SilhouetteConsumer and everything in mixin/ (SRG names).
Run from anywhere: python tools/port120.py
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'neoforge-1.21.1', 'src', 'dev', 'asterion', 'astral')
DST = os.path.join(ROOT, 'forge-1.20.1', 'src', 'dev', 'asterion', 'astral')

DERIVED = [
    'Exchange.java', 'Looks.java', 'client/ModelCompat.java',
    'AstralBodyEntity.java', 'AstralCommands.java', 'AstralConfig.java', 'AstralEvents.java', 'AstralManager.java',
    'AstralRegistry.java',
    'client/AstralBodyRenderer.java', 'client/AstralFx.java', 'client/AstralHud.java', 'client/AstralParticles.java',
    'client/AstralRenderTypes.java', 'client/ClientAstral.java', 'client/CordRenderer.java', 'client/FlightAnimator.java', 'client/FlightPose.java', 'client/FlightMotion.java', 'client/EmfCompat.java', 'client/EmfPoseHook.java', 'client/PoseStash.java', 'client/CombatCompat.java', 'client/CombatPose.java',
    'client/GhostBuffers.java', 'client/GhostRenderer.java', 'client/MeditatingModel.java', 'client/MeditationAnimator.java',
    'Telekinesis.java', 'TelekineticBlockEntity.java',
    'client/ClientTelekinesis.java', 'client/TelekineticBlockRenderer.java', 'client/SolidView.java', 'client/TkFlight.java',
    'Teleport.java', 'client/ClientTeleport.java', 'client/TeleportMapScreen.java', 'client/ClientEsp.java', 'client/ClientCast.java', 'client/TeleportSkyScreen.java', 'client/GlitterFx.java', 'Fx.java', 'client/ClientFx.java', 'client/SonicFx.java',
    'Pocket.java', 'client/ClientPocket.java', 'client/PocketSky.java',
    'Tune.java', 'Ruin.java', 'Blast.java', 'Marvels.java', 'MarvelEntity.java', 'client/Gl.java', 'client/Ground.java', 'client/Motes.java', 'client/Rubble.java', 'client/Swarm.java', 'client/Lumen.java',
    'client/Spectacle.java', 'client/Mantle.java', 'client/MarvelRenderer.java',
    'BlackHoleEntity.java', 'HoleDebrisEntity.java', 'BlackHoles.java', 'client/BlackHoleRenderer.java', 'client/HoleDebrisRenderer.java', 'client/ClientHoles.java', 'client/HoleHands.java',
    'Skill.java', 'client/AuraOutline.java', 'client/CastThread.java', 'client/HandAura.java', 'client/BodyAura.java', 'client/AuraLayer.java', 'client/EyeGlow.java',
    'SkillTree.java', 'Powers.java', 'GravityShift.java', 'GravityFieldEntity.java', 'Rifts.java', 'RiftEntity.java',
    'AstralDoubleEntity.java', 'Doubles.java', 'Mending.java', 'Dreams.java',
    'client/ClientPowers.java', 'client/PowerWheelScreen.java', 'client/StarTreeScreen.java', 'client/RiftRenderer.java', 'client/RiftView.java',
    'client/GravityFieldRenderer.java', 'client/AstralDoubleRenderer.java', 'AstralSounds.java', 'client/AstralHum.java',
    'client/Steering.java', 'client/Pad.java', 'RiftLand.java', 'client/FarLand.java',
    'client/GrimoireModel.java', 'client/GrimoireLayer.java', 'client/GrimoireScreen.java', 'client/GrimoireNotes.java',
    'StarfallEntity.java', 'Starfall.java', 'client/Vfx.java', 'client/ScreenFx.java', 'client/ClientStarfall.java', 'client/StarfallRenderer.java', 'client/PlayerFx.java',
]

BULK = [
    ('net.neoforged.neoforge.common.ModConfigSpec', 'net.minecraftforge.common.ForgeConfigSpec'),
    ('ModConfigSpec', 'ForgeConfigSpec'),
    ('net.neoforged.bus.api.SubscribeEvent', 'net.minecraftforge.eventbus.api.SubscribeEvent'),
    ('net.neoforged.api.distmarker.Dist', 'net.minecraftforge.api.distmarker.Dist'),
    ('net.neoforged.neoforge.client.settings.KeyConflictContext', 'net.minecraftforge.client.settings.KeyConflictContext'),
    ('net.neoforged.neoforge.client.settings.KeyModifier', 'net.minecraftforge.client.settings.KeyModifier'),
    ('Items.WIND_CHARGE', 'Items.FIRE_CHARGE'),
    ('net.neoforged.neoforge.event.', 'net.minecraftforge.event.'),
    ('net.neoforged.neoforge.client.event.', 'net.minecraftforge.client.event.'),
    ('EquipmentSlot.Type.HUMANOID_ARMOR', 'EquipmentSlot.Type.ARMOR'),
    ('case HUMANOID_ARMOR', 'case ARMOR'),
    ('net.neoforged.neoforge.common.Tags', 'net.minecraftforge.common.Tags'),
    ('net.neoforged.neoforge.common.util.BlockSnapshot', 'net.minecraftforge.common.util.BlockSnapshot'),
    ('net.neoforged.bus.api.EventPriority', 'net.minecraftforge.eventbus.api.EventPriority'),
]

# per file: (old, new) pairs that must each match
SPECIFIC = {
    'MarvelEntity.java': [
        ('getAddEntityPacket(net.minecraft.server.level.ServerEntity se)', 'getAddEntityPacket()'),
        ('ClientboundAddEntityPacket(this, se, ', 'ClientboundAddEntityPacket(this, '),
        ('defineSynchedData(SynchedEntityData.Builder builder)', 'defineSynchedData()'),
        ('        builder.define(KIND, 0);\n        builder.define(PHASE, 0);\n        builder.define(SINCE, 0);\n        builder.define(AGE, 0);\n        builder.define(SIZE, 1.0F);\n        builder.define(CHARGE, 0.0F);\n        builder.define(AIM, ',
         '        entityData.define(KIND, 0);\n        entityData.define(PHASE, 0);\n        entityData.define(SINCE, 0);\n        entityData.define(AGE, 0);\n        entityData.define(SIZE, 1.0F);\n        entityData.define(CHARGE, 0.0F);\n        entityData.define(AIM, '),
    ],
    'client/Ground.java': [
        ('net.minecraft.world.level.chunk.status.ChunkStatus', 'net.minecraft.world.level.chunk.ChunkStatus'),
    ],
    'StarfallEntity.java': [
        ('getAddEntityPacket(net.minecraft.server.level.ServerEntity se)', 'getAddEntityPacket()'),
        ('ClientboundAddEntityPacket(this, se, ', 'ClientboundAddEntityPacket(this, '),
        ('defineSynchedData(SynchedEntityData.Builder builder)', 'defineSynchedData()'),
        ('        builder.define(RADIUS, 12.0F);\n        builder.define(HEIGHT, 30.0F);\n        builder.define(STARS, 9);\n        builder.define(SHAPE, 0);',
         '        entityData.define(RADIUS, 12.0F);\n        entityData.define(HEIGHT, 30.0F);\n        entityData.define(STARS, 9);\n        entityData.define(SHAPE, 0);'),
    ],
    'client/Vfx.java': [
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
        ('vc.addVertex(m, x, y, z).setUv(u, w).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();'),
    ],
    'RiftLand.java': [
        ('p.connection.send(new ClientboundForgetLevelChunkPacket(new ChunkPos(at)));', 'p.connection.send(new ClientboundForgetLevelChunkPacket(ChunkPos.getX(at), ChunkPos.getZ(at)));'),
        ('return p.getChunkTrackingView().contains(ChunkPos.getX(at), ChunkPos.getZ(at));',
         'net.minecraft.core.SectionPos s = p.getLastSectionPos();\n        return net.minecraft.server.level.ChunkMap.isChunkInRange(ChunkPos.getX(at), ChunkPos.getZ(at), s.x(), s.z(), p.server.getPlayerList().getViewDistance());'),
        ('p.connection.send(c.getAuxLightManager(c.getPos()).sendLightDataTo(new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null)));',
         'p.connection.send(new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null));'),
    ],
    'client/FarLand.java': [
        ('import net.neoforged.neoforge.common.NeoForge;', 'import net.minecraftforge.common.MinecraftForge;'),
        ('NeoForge.EVENT_BUS.post(new ChunkEvent.Load(c, false));', 'MinecraftForge.EVENT_BUS.post(new ChunkEvent.Load(c, false));'),
        ('NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(c));', 'MinecraftForge.EVENT_BUS.post(new ChunkEvent.Unload(c));'),
        ('new ClientboundForgetLevelChunkPacket(p)', 'new ClientboundForgetLevelChunkPacket(p.x, p.z)'),
    ],
    'AstralBodyEntity.java': [
        ("""    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(WORN, false);
    }""", """    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
        entityData.define(WORN, false);
    }"""),
    ],
    'AstralManager.java': [
        ('import net.neoforged.neoforge.network.PacketDistributor;\n', ''),
        ('PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, stateOf(p));', 'AstralNetwork.sendTrackingAndSelf(p, stateOf(p));'),
        ('PacketDistributor.sendToPlayer(viewer, stateOf(target));', 'AstralNetwork.sendToPlayer(viewer, stateOf(target));'),
        ('PacketDistributor.sendToPlayersTrackingEntity(p, new AstralNetwork.MeditatePayload(p.getUUID(), on));',
         'AstralNetwork.sendTracking(p, new AstralNetwork.MeditatePayload(p.getUUID(), on));'),
    ],
    'AstralEvents.java': [
        ('import net.neoforged.neoforge.common.util.TriState;\n', ''),
        ('import net.minecraftforge.event.entity.living.LivingIncomingDamageEvent;', 'import net.minecraftforge.event.entity.living.LivingAttackEvent;'),
        ('import net.minecraftforge.event.entity.player.ItemEntityPickupEvent;', 'import net.minecraftforge.event.entity.player.EntityItemPickupEvent;'),
        ('import net.minecraftforge.event.tick.PlayerTickEvent;', 'import net.minecraftforge.event.TickEvent;'),
        ('import net.minecraftforge.event.tick.ServerTickEvent;\n', ''),
        ('    public static void onServerTick(ServerTickEvent.Post e) {\n        Ruin.tick(e.getServer());', '    public static void onServerTick(TickEvent.ServerTickEvent e) {\n        if (e.phase == TickEvent.Phase.END) Ruin.tick(e.getServer());'),
        ("""    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) {""", """    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p) {"""),
        ("""    public static void onPickup(ItemEntityPickupEvent.Pre e) {
        if (noHands(e.getPlayer())) e.setCanPickup(TriState.FALSE);""", """    public static void onPickup(EntityItemPickupEvent e) {
        if (noHands(e.getEntity())) e.setCanceled(true);"""),
        ('else if (intangible(e.getEntity())) e.setUseItem(TriState.FALSE);',
         'else if (intangible(e.getEntity())) e.setUseItem(net.minecraftforge.eventbus.api.Event.Result.DENY);'),
        ('public static void onIncomingDamage(LivingIncomingDamageEvent e) {', 'public static void onIncomingDamage(LivingAttackEvent e) {'),
        ('public static void onShieldDamage(LivingIncomingDamageEvent e) {', 'public static void onShieldDamage(LivingHurtEvent e) {'),
        ('import net.minecraftforge.event.entity.living.LivingAttackEvent;', 'import net.minecraftforge.event.entity.living.LivingAttackEvent;\nimport net.minecraftforge.event.entity.living.LivingHurtEvent;'),
        ('e.getNewAboutToBeSetTarget()', 'e.getNewTarget()'),
        ('e.setNewAboutToBeSetTarget(', 'e.setNewTarget('),
    ],
    'client/ClientAstral.java': [
        # Forge 1.20.1 hands over the projection as the pose once the level is done, so the level's own is kept from the stage before
        ("""    public static void onRenderLevel(RenderLevelStageEvent e) {
""", """    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) LEVEL_POSE.set(e.getPoseStack().last().pose());
"""),
        ("""    /** Last of all, for controller mods""", """    private static final org.joml.Matrix4f LEVEL_POSE = new org.joml.Matrix4f();

    /** How the level itself was seen this frame. */
    private static com.mojang.blaze3d.vertex.PoseStack level(RenderLevelStageEvent e) {
        com.mojang.blaze3d.vertex.PoseStack ps = new com.mojang.blaze3d.vertex.PoseStack();
        ps.mulPoseMatrix(LEVEL_POSE);
        ps.last().normal().set(LEVEL_POSE);
        return ps;
    }

    /** Last of all, for controller mods"""),
        ('e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);', 'e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);'),
        ('RiftView.renderLast(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'RiftView.renderLast(level(e), e.getCamera(), e.getPartialTick());'),
        ('BodyAura.finish(e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'BodyAura.finish(e.getPartialTick());'),
        ('ClientPowers.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'ClientPowers.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('StarTreeScreen.renderSky(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'StarTreeScreen.renderSky(level(e), e.getCamera(), e.getPartialTick());'),
        ('ClientPocket.renderLast(e.getPoseStack(), e.getModelViewMatrix(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'ClientPocket.renderLast(level(e), e.getCamera(), e.getPartialTick());'),
        ('import net.minecraftforge.client.event.ClientTickEvent;\n', ''),
        ('import net.minecraftforge.client.event.RenderGuiLayerEvent;', 'import net.minecraftforge.client.event.RenderGuiOverlayEvent;'),
        ('import net.neoforged.neoforge.client.gui.VanillaGuiLayers;',
         'import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;\nimport net.minecraftforge.event.TickEvent;\n'
         'import net.minecraftforge.fml.common.Mod;\nimport dev.asterion.astral.AstralProjection;\n'
         'import net.minecraftforge.api.distmarker.Dist;\nimport net.minecraft.resources.ResourceLocation;'),
        ('import net.neoforged.neoforge.network.PacketDistributor;\n', ''),
        ('/** Client state of every projecting player, the keys, and the game-bus client hooks. */\npublic final class ClientAstral {',
         '/** Client state of every projecting player, the keys, and the game-bus client hooks. */\n'
         '@Mod.EventBusSubscriber(modid = AstralProjection.MODID, value = Dist.CLIENT)\npublic final class ClientAstral {'),
        ('PacketDistributor.sendToServer(new AstralNetwork.ActionPayload(action));', 'AstralNetwork.sendToServer(new AstralNetwork.ActionPayload(action));'),
        ("""    public static void onClientTickPre(ClientTickEvent.Pre e) {
        Minecraft mc""", """    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase == TickEvent.Phase.START) tickPre();
        else tickPost();
    }

    private static void tickPre() {
        Minecraft mc"""),
        ("""    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post e) {
        Minecraft mc""", """    private static void tickPost() {
        Minecraft mc"""),
        ('CordRenderer.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'CordRenderer.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('AstralFx.upload(e.getCamera(), e.getProjectionMatrix(), e.getModelViewMatrix(), e.getPartialTick().getGameTimeDeltaPartialTick(false));', 'AstralFx.upload(e.getCamera(), e.getProjectionMatrix(), level(e).last().pose(), e.getPartialTick());'),
        ('ClientTelekinesis.renderShields(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'ClientTelekinesis.renderShields(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('ClientCast.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'ClientCast.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('ClientFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'ClientFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('PlayerFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'PlayerFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('SonicFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'SonicFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('GlitterFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'GlitterFx.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('ClientEsp.render(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'ClientEsp.render(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ('ClientTeleport.renderMarker(e.getPoseStack(), e.getCamera(), e.getPartialTick().getGameTimeDeltaPartialTick(false));',
         'ClientTeleport.renderMarker(e.getPoseStack(), e.getCamera(), e.getPartialTick());'),
        ("""    public static void onGuiLayer(RenderGuiLayerEvent.Pre e) {
        var name = e.getName();
        if (StarTreeScreen.showing()) {
            e.setCanceled(true); // only the stars
            return;
        }
        if (ClientTeleport.viewRaised() && name.equals(VanillaGuiLayers.CROSSHAIR)) {
            e.setCanceled(true); // the view is out of your eyes
            return;
        }
        if (isLocalAstral() && (name.equals(VanillaGuiLayers.PLAYER_HEALTH) || name.equals(VanillaGuiLayers.ARMOR_LEVEL) || name.equals(VanillaGuiLayers.FOOD_LEVEL)
                || name.equals(VanillaGuiLayers.AIR_LEVEL) || name.equals(VanillaGuiLayers.VEHICLE_HEALTH))) {
            // a spirit has no hunger and no hearts to watch; the screen edges warn of danger instead
            e.setCanceled(true);
            return;
        }
        if (ClientPocket.hidesLayer(name.toString())) {
            e.setCanceled(true); // in the pocket realm: no hotbar or bars, the slots still work
            return;
        }
        if (!isLocalIntangible() || !AstralConfig.HIDE_HOTBAR.get()) return;
        if (name.equals(VanillaGuiLayers.HOTBAR) || name.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || name.equals(VanillaGuiLayers.SELECTED_ITEM_NAME)) {
            e.setCanceled(true);
        }
    }""", """    public static void onGuiOverlay(RenderGuiOverlayEvent.Pre e) {
        ResourceLocation name = e.getOverlay().id();
        if (StarTreeScreen.showing()) {
            e.setCanceled(true); // only the stars
            return;
        }
        if (ClientTeleport.viewRaised() && name.equals(VanillaGuiOverlay.CROSSHAIR.id())) {
            e.setCanceled(true); // the view is out of your eyes
            return;
        }
        if (isLocalAstral() && (name.equals(VanillaGuiOverlay.PLAYER_HEALTH.id()) || name.equals(VanillaGuiOverlay.ARMOR_LEVEL.id()) || name.equals(VanillaGuiOverlay.FOOD_LEVEL.id())
                || name.equals(VanillaGuiOverlay.AIR_LEVEL.id()) || name.equals(VanillaGuiOverlay.MOUNT_HEALTH.id()))) {
            // a spirit has no hunger and no hearts to watch; the screen edges warn of danger instead
            e.setCanceled(true);
            return;
        }
        if (ClientPocket.hidesLayer(name.toString())) {
            e.setCanceled(true); // in the pocket realm: no hotbar or bars, the slots still work
            return;
        }
        if (!isLocalIntangible() || !AstralConfig.HIDE_HOTBAR.get()) return;
        if (name.equals(VanillaGuiOverlay.HOTBAR.id()) || name.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id())
                || name.equals(VanillaGuiOverlay.ITEM_NAME.id())) {
            e.setCanceled(true);
        }
    }"""),
    ],
    'Telekinesis.java': [
        ('import net.neoforged.neoforge.common.NeoForge;', 'import net.minecraftforge.common.MinecraftForge;'),
        ('return NeoForge.EVENT_BUS.post(event).isCanceled();', 'return MinecraftForge.EVENT_BUS.post(event);'),
        ('import net.minecraftforge.event.EventHooks;', 'import net.minecraftforge.event.ForgeEventFactory;'),
        ('denied = EventHooks.onBlockPlace(owner, snap, e.face());', 'denied = ForgeEventFactory.onBlockPlace(owner, snap, e.face());'),
    ],
    'TelekineticBlockEntity.java': [
        ("""    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK, Blocks.STONE.defaultBlockState());
        builder.define(OWNER, -1);
        builder.define(MODE, ORBIT);
        builder.define(SLOT, 0);
        builder.define(TARGET, BlockPos.ZERO);
        builder.define(DIST, 4.0F);
    }""", """    protected void defineSynchedData() {
        entityData.define(BLOCK, Blocks.STONE.defaultBlockState());
        entityData.define(OWNER, -1);
        entityData.define(MODE, ORBIT);
        entityData.define(SLOT, 0);
        entityData.define(TARGET, BlockPos.ZERO);
        entityData.define(DIST, 4.0F);
    }"""),
    ],
    'client/ClientTelekinesis.java': [
        ('double d = e.getScrollDeltaY();', 'double d = e.getScrollDelta();'),
        ('vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);',
         'vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();'),
    ],
    'client/AstralHud.java': [
        ('import net.minecraft.client.DeltaTracker;\n', 'import net.minecraftforge.client.gui.overlay.ForgeGui;\n'),
        ('    public static void render(GuiGraphics g, DeltaTracker delta) {',
         '    public static void render(ForgeGui gui, GuiGraphics g, float pt, int screenW, int screenH) {'),
        ('        float pt = delta.getGameTimeDeltaPartialTick(false);\n', ''),
    ],
    'client/GhostRenderer.java': [
        ('ResourceLocation skin = p.getSkin().texture();', 'ResourceLocation skin = p.getSkinTextureLocation();'),
        ('acp.getSkin().texture()', 'acp.getSkinTextureLocation()'),
        ('pl.getSkin().texture()', 'pl.getSkinTextureLocation()'),
    ],
    'client/ClientTeleport.java': [
        ('return info != null ? info.getSkin().texture() : DefaultPlayerSkin.get(id).texture();',
         'return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id);'),
    ],
    'client/ClientCast.java': [
        ('acp.getSkin().texture()', 'acp.getSkinTextureLocation()'),
        ('vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(r, g, b, a);',
         'vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, a).endVertex();'),
    ],
    'client/ClientFx.java': [
        ('vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(r, g, b, a);',
         'vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, a).endVertex();'),
    ],
    'BlackHoleEntity.java': [
        ("""    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE, 0.0F);
        builder.define(REACH, 16.0F);
        builder.define(FULL, BLACK_SIZE);
        builder.define(PHASE, OPEN);
        builder.define(CHARGE, 0.0F);
        builder.define(HOLDER, -1);
        builder.define(BLAST, 0.0F);
    }""", """    protected void defineSynchedData() {
        entityData.define(SIZE, 0.0F);
        entityData.define(REACH, 16.0F);
        entityData.define(FULL, BLACK_SIZE);
        entityData.define(PHASE, OPEN);
        entityData.define(CHARGE, 0.0F);
        entityData.define(HOLDER, -1);
        entityData.define(BLAST, 0.0F);
    }"""),
    ],
    'HoleDebrisEntity.java': [
        ("""    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BLOCK, Blocks.STONE.defaultBlockState());
    }""", """    protected void defineSynchedData() {
        entityData.define(BLOCK, Blocks.STONE.defaultBlockState());
    }"""),
    ],
    'client/EyeGlow.java': [
        ('look(player.getSkin().texture())', 'look(player.getSkinTextureLocation())'),
        ('vc.addVertex(m, x, y, z).setUv(u, v).setColor(hat, 0.0F, 0.0F, k);', 'vc.vertex(m, x, y, z).uv(u, v).color(hat, 0.0F, 0.0F, k).endVertex();'),
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
    ],
    'client/AuraLayer.java': [
        ('import com.mojang.blaze3d.vertex.ByteBufferBuilder;', 'import com.mojang.blaze3d.vertex.BufferBuilder;'),
        ('MultiBufferSource.immediate(new ByteBufferBuilder(1 << 13))', 'MultiBufferSource.immediate(new BufferBuilder(1 << 13))'),
    ],
    'client/CastThread.java': [
        ('vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setUv(u, v).setColor(r, g, b, a);',
         'vc.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).uv(u, v).color(r, g, b, a).endVertex();'),
    ],
    'client/AuraOutline.java': [
        ('import com.mojang.blaze3d.vertex.VertexFormatElement;', 'import com.mojang.blaze3d.vertex.DefaultVertexFormat;'),
        ('!r.format().contains(VertexFormatElement.UV0)', '!r.format().getElements().contains(DefaultVertexFormat.ELEMENT_UV0)'),
    ],
    'client/BlackHoleRenderer.java': [
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
    ],
    'Pocket.java': [
        ('ItemStack.isSameItemSameComponents(kind, stack)', 'ItemStack.isSameItemSameTags(kind, stack)'),
        ('return (CompoundTag) stack.copyWithCount(1).save(reg);', 'return stack.copyWithCount(1).save(new CompoundTag());'),
        ('return ItemStack.parseOptional(reg, tag);', 'return ItemStack.of(tag);'),
        ('p.registryAccess()', 'p.level().registryAccess()'),
    ],
    'client/ClientPocket.java': [
        ('''    static void renderLast(PoseStack ps, Matrix4f view, Camera camera, float pt) {''', '''    static void renderLast(PoseStack ps, Camera camera, float pt) {'''),
        ('''        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            render(ps, camera, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
''', '''        render(ps, camera, pt); // here the pose already holds the view
'''),
        ('vc.addVertex(m, x, y, z).setColor(0.0F, 0.0F, 0.0F, 1.0F);', 'vc.vertex(m, x, y, z).color(0.0F, 0.0F, 0.0F, 1.0F).endVertex();'),
    ],
    'client/PocketSky.java': [
        ('vc.addVertex(m, x, y, z).setUv(u, w).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();'),
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
    ],
    'client/SonicFx.java': [
        ('vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);',
         'vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();'),
        ('vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setUv(0.25F, 0.5F).setColor(255, 255, 255, 255);',
         'vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv(0.25F, 0.5F).color(255, 255, 255, 255).endVertex();'),
    ],
    'client/GlitterFx.java': [
        ('vc.addVertex(m, x, y, z).setUv(u, w).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).uv(u, w).color(r, g, b, a).endVertex();'),
    ],
    'client/TeleportSkyScreen.java': [
        ('    public boolean mouseScrolled(double mx, double my, double sx, double sy) {\n        if (sy != 0) ClientTeleport.skyZoom(sy);',
         '    public boolean mouseScrolled(double mx, double my, double sy) {\n        if (sy != 0) ClientTeleport.skyZoom(sy);'),
    ],
    'client/TeleportMapScreen.java': [
        ('    public boolean mouseScrolled(double mx, double my, double sx, double sy) {\n        return scroll(sy);',
         '    public boolean mouseScrolled(double mx, double my, double amount) {\n        return scroll(amount);'),
    ],
    'client/CordRenderer.java': [
        ('vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);',
         'vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();'),
    ],
    'client/StarTreeScreen.java': [
        ('static void renderSky(PoseStack ps, Matrix4f view, Camera camera, float pt) {', 'static void renderSky(PoseStack ps, Camera camera, float pt) {'),
        ('''        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            draw(ps, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
''', '''        draw(ps, pt); // here the pose already holds the view
'''),
    ],
    'client/PowerWheelScreen.java': [
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
    ],
    'client/RiftView.java': [
        ('''    static void renderLast(PoseStack ps, Matrix4f view, Camera cam, float pt) {''', '''    static void renderLast(PoseStack ps, Camera cam, float pt) {'''),
        ('''        org.joml.Matrix4fStack mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            draw(ps, cam, pt);
        } finally {
            mv.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
''', '''        draw(ps, cam, pt); // here the pose already holds the view
'''),
        ('''        baseYaw = viewYaw = cam.getYRot();
        basePitch = viewPitch = cam.getXRot();
        baseRoll = viewRoll = cam.getRoll();
''', '''        baseYaw = cam.getYRot();
        basePitch = cam.getXRot();
        // here the sways are added after the camera is set up
        var angles = net.minecraftforge.client.ForgeHooksClient.onCameraSetup(gr, cam, pt);
        viewYaw = angles.getYaw();
        viewPitch = angles.getPitch();
        viewRoll = angles.getRoll();
'''),
    ],
    'client/RiftRenderer.java': [
        ('vc.addVertex(m, x, y, z).setUv(u, v).setColor(own, 1.0F, 1.0F, k);', 'vc.vertex(m, x, y, z).uv(u, v).color(own, 1.0F, 1.0F, k).endVertex();'),
        ('vc.addVertex(m, x, y, z).setColor(r, g, b, a);', 'vc.vertex(m, x, y, z).color(r, g, b, a).endVertex();'),
    ],
    'client/GravityFieldRenderer.java': [
        ('vc.addVertex(m, x, y, z).setColor(0.5F, 0.48F, 1.0F, Math.min(1.0F, a));', 'vc.vertex(m, x, y, z).color(0.5F, 0.48F, 1.0F, Math.min(1.0F, a)).endVertex();'),
    ],
    'RiftEntity.java': [
        ('defineSynchedData(SynchedEntityData.Builder builder)', 'defineSynchedData()'),
        ('builder.define(', 'entityData.define('),
    ],
    'GravityFieldEntity.java': [
        ('defineSynchedData(SynchedEntityData.Builder builder)', 'defineSynchedData()'),
        ('builder.define(', 'entityData.define('),
    ],
    'client/AstralBodyRenderer.java': [
        ('renderNameTag(entity, entity.getDisplayName(), ps, buffers, light, pt);',
         'renderNameTag(entity, entity.getDisplayName(), ps, buffers, light);'),
        ('import net.minecraft.client.resources.PlayerSkin;\n', ''),
        ("""    static PlayerSkin skinOf(AstralBodyEntity e) {
        UUID owner = e.getOwnerId().orElse(null);
        Minecraft mc = Minecraft.getInstance();
        if (owner != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(owner);
            if (info != null) return info.getSkin();
        }
        return DefaultPlayerSkin.get(owner != null ? owner : e.getUUID());
    }""", """    private static PlayerInfo infoOf(AstralBodyEntity e) {
        UUID owner = e.getOwnerId().orElse(null);
        Minecraft mc = Minecraft.getInstance();
        return owner != null && mc.getConnection() != null ? mc.getConnection().getPlayerInfo(owner) : null;
    }

    private static UUID skinId(AstralBodyEntity e) {
        return e.getOwnerId().orElse(e.getUUID());
    }

    static boolean slimSkin(AstralBodyEntity e) {
        PlayerInfo info = infoOf(e);
        return "slim".equals(info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(skinId(e)));
    }"""),
        ('''    static boolean slimSkin(AstralBodyEntity e) {
        return skinOf(e).model() == PlayerSkin.Model.SLIM;
    }

''', ''),
        ("""        vc.addVertex(m, x, 0.0F, z).setColor(col, col, col, col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(ps.last(), 0.0F, 1.0F, 0.0F);""",
         """        vc.vertex(m, x, 0.0F, z).color(col, col, col, col).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(ps.last().normal(), 0.0F, 1.0F, 0.0F).endVertex();"""),
        ('        return skinOf(e).texture();', """        PlayerInfo info = infoOf(e);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(skinId(e));"""),
    ],
}


def main():
    for rel in DERIVED:
        with open(os.path.join(SRC, rel), encoding='utf-8') as f:
            s = f.read()
        for a, b in BULK:
            s = s.replace(a, b)
        for a, b in SPECIFIC.get(rel, []):
            if a not in s:
                sys.exit(f'port120: {rel}: expected text not found:\n{a[:200]}')
            s = s.replace(a, b)
        if 'neoforged' in s:
            sys.exit(f'port120: {rel}: still mentions neoforged')
        out = os.path.join(DST, rel)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        with open(out, 'w', encoding='utf-8', newline='\n') as f:
            f.write(s)
    print(f'port120: regenerated {len(DERIVED)} files')


if __name__ == '__main__':
    main()
