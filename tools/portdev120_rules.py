BUS = [('net.neoforged.fml.common.EventBusSubscriber', 'net.minecraftforge.fml.common.Mod.EventBusSubscriber'),
       ('import net.minecraftforge.client.event.RenderFrameEvent;', 'import net.minecraftforge.event.TickEvent;'),
       ('RenderFrameEvent.Post e) {\n', 'TickEvent.RenderTickEvent e) {\n        if (e.phase != TickEvent.Phase.END) return;\n')]
RULES['TestFilm.java'] = BUS + [('getDeclaredMethod("setPosition"', 'getDeclaredMethod("m_90584_"')]
RULES['TestDriver.java'] = BUS + [('import net.minecraftforge.client.event.ClientTickEvent;\n', ''),
    ('ClientTickEvent.Post e) {\n', 'TickEvent.ClientTickEvent e) {\n        if (e.phase != TickEvent.Phase.END) return;\n'),
    ('.openWorld(v[0], () -> { })', '.loadLevel(mc.screen, v[0])'), ('::createNormalWorldDimensions, mc.screen)', '::createNormalWorldDimensions)'),
    ('        TestBot.tick(mc);\n', ''), ('case "bot" -> TestBot.run(mc, rest);', 'case "bot" -> { }'), ('case "who" -> TestBot.look(mc);', 'case "who" -> { }'),
    ('case "pad" -> TestPad.run(mc, rest);', 'case "pad" -> { }'),
    ('getDeclaredField("clickCount")', 'getDeclaredField("f_90818_")'), ('{"xpos", "ypos"}', '{"f_91507_", "f_91508_"}'),
    ('"soundEngine"', '"f_120349_"'), ('"instanceToChannel"', '"f_120226_"'), ('equals("effectActive")', 'equals("f_109053_")'),
    ('net.neoforged.neoforge.network.PacketDistributor.sendToServer', 'dev.asterion.astral.AstralNetwork.sendToServer')]
