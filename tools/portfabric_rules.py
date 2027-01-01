# Per file: (text, its replacement); each must be found. DATA files keep things on a player.
KEYS = [('import net.minecraft.client.KeyMapping;', 'import dev.asterion.astral.fabric.neoforge.client.settings.AstralKey;\nimport net.minecraft.client.KeyMapping;'),
        ('final KeyMapping KEY_', 'final AstralKey KEY_')]
SPECIFIC = {
    'client/ClientAstral.java': KEYS + [('new KeyMapping(', 'new AstralKey(')],
    'client/ClientEsp.java': KEYS,
    'client/ClientHoles.java': KEYS,
    'client/ClientTelekinesis.java': KEYS,
    'client/ClientTeleport.java': KEYS,
    'client/ClientPowers.java': KEYS + [('new KeyMapping(', 'new AstralKey('), ('static KeyMapping key(', 'static AstralKey key('),
        ('(k.getKeyModifier() != KeyModifier.SHIFT || Pad.held(k))', '(!(k instanceof AstralKey a) || a.getKeyModifier() != KeyModifier.SHIFT || Pad.held(k))')],
    'client/PowerWheelScreen.java': [('k.getKey()', 'net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(k)')],
    'client/AstralFx.java': [('gr.loadEffect(SHADER)', '((dev.asterion.astral.fabric.mixin.client.GameRendererAccess) gr).asterian_astral$load(SHADER)')],
    'client/TestFilm.java': [('getDeclaredMethod("setPosition"', 'getDeclaredMethod("method_19327"')],
    # looked up by name while the game runs: Fabric's own names
    'client/TestDriver.java': [('getDeclaredField("clickCount")', 'getDeclaredField("field_1661")'), ('{"xpos", "ypos"}', '{"field_1795", "field_1794"}'),
        ('"soundEngine"', '"field_5590"'), ('"instanceToChannel"', '"field_18950"'), ('equals("effectActive")', 'equals("field_4013")'),
        ('        TestBot.tick(mc);\n', ''), ('case "bot" -> TestBot.run(mc, rest);', 'case "bot" -> { }'), ('case "who" -> TestBot.look(mc);', 'case "who" -> { }'),
        ('"DBG key {} = {} {}"', '"DBG key {} = {}"'), (', k.getDefaultKeyModifier(), k.getDefaultKey().getName()', ', k.getDefaultKey().getName()'),
        ('if (k != null) k.setKeyModifierAndCode(', 'if (k instanceof dev.asterion.astral.fabric.neoforge.client.settings.AstralKey ak) ak.setKeyModifierAndCode('), ('KeyModifier.SHIFT, k.getKey())', 'KeyModifier.SHIFT, ak.getKey())')],
    'mixin/client/CameraMixin.java': [('    @Shadow\n    protected abstract void setRotation(float yaw, float pitch, float roll);\n\n', ''),
        ('            setRotation(dev', '            ((dev.asterion.astral.fabric.Turned) this).asterian_astral$turn(dev')],
    'client/RiftView.java': [('cam.getRoll()', 'dev.asterion.astral.fabric.Turned.roll(cam)')],
    'client/FarLand.java': [('import dev.asterion.astral.fabric.neoforge.common.NeoForge;\nimport dev.asterion.astral.fabric.neoforge.event.level.ChunkEvent;\n', 'import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;\n'),
        ('NeoForge.EVENT_BUS.post(new ChunkEvent.Load(c, false));', 'ClientChunkEvents.CHUNK_LOAD.invoker().onChunkLoad(in, c);'),
        ('NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(c));', 'ClientChunkEvents.CHUNK_UNLOAD.invoker().onChunkUnload(in, c);')],
    'RiftLand.java': [('c.getAuxLightManager(c.getPos()).sendLightDataTo(new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null))', 'new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null)')],
    'Telekinesis.java': [('import dev.asterion.astral.fabric.neoforge.common.util.BlockSnapshot;\nimport dev.asterion.astral.fabric.neoforge.event.EventHooks;\n', 'import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;\n'),
        ('import dev.asterion.astral.fabric.neoforge.common.NeoForge;\n', ''),
        ('return NeoForge.EVENT_BUS.post(event).isCanceled();', 'return !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(event.level, event.getPlayer(), event.pos, event.state, event.level.getBlockEntity(event.pos));'),
        ('        BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, pos);\n', ''),
        ('denied = EventHooks.onBlockPlace(owner, snap, e.face());', 'denied = !level.mayInteract(owner, pos); // Fabric has no event for a block being placed')],
}
import re as _re
GENERAL = [(_re.compile(r'\b(\w+)\.getPersistentData\(\)'), r'dev.asterion.astral.fabric.Kept.of(\1)')]
