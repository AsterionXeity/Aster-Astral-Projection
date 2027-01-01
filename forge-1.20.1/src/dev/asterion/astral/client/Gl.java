package dev.asterion.astral.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import dev.asterion.astral.AstralProjection;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryStack;

/**
 * The thin layer under the mod's own renderer: shader programs of shaders/gpu, pictures to draw into, and the state the
 * game believes the graphics card to be in, put away before drawing and given back after. Goes through the game's own
 * state keeper wherever it keeps count, so neither it nor a shader pack is surprised.
 */
final class Gl {
    private static final int UNITS = 8;

    private Gl() {}

    // ------------------------------------------------------------------ programs

    static final class Prog {
        final int id;
        private final Map<String, Integer> at = new HashMap<>();

        Prog(int id) {
            this.id = id;
        }

        Prog use() {
            GlStateManager._glUseProgram(id);
            return this;
        }

        private int at(String name) {
            return at.computeIfAbsent(name, n -> GL20.glGetUniformLocation(id, n));
        }

        Prog i(String n, int v) {
            GL20.glUniform1i(at(n), v);
            return this;
        }

        Prog i(String n, int a, int b) {
            GL20.glUniform2i(at(n), a, b);
            return this;
        }

        Prog f(String n, float v) {
            GL20.glUniform1f(at(n), v);
            return this;
        }

        Prog f(String n, float a, float b) {
            GL20.glUniform2f(at(n), a, b);
            return this;
        }

        Prog f(String n, float a, float b, float c) {
            GL20.glUniform3f(at(n), a, b, c);
            return this;
        }

        Prog f(String n, float a, float b, float c, float d) {
            GL20.glUniform4f(at(n), a, b, c, d);
            return this;
        }

        /** An array of vec4. */
        Prog v4(String n, float[] v) {
            GL20.glUniform4fv(at(n), v);
            return this;
        }

        Prog mat(String n, Matrix4f m) {
            try (MemoryStack st = MemoryStack.stackPush()) {
                FloatBuffer b = st.mallocFloat(16);
                m.get(b);
                GL20.glUniformMatrix4fv(at(n), false, b);
            }
            return this;
        }

        void delete() {
            GL20.glDeleteProgram(id);
        }
    }

    private static String source(String name) throws IOException {
        var res = Minecraft.getInstance().getResourceManager().getResource(AstralProjection.id("shaders/gpu/" + name)).orElseThrow(() -> new IOException("missing " + name));
        try (InputStream in = res.open()) {
            StringBuilder out = new StringBuilder();
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                if (l.startsWith("//#include ")) out.append(source(l.substring(11).trim()));
                else out.append(l);
                out.append('\n');
            }
            return out.toString();
        }
    }

    private static int shader(int kind, String name) throws IOException {
        int s = GL20.glCreateShader(kind);
        GL20.glShaderSource(s, source(name));
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
            String why = GL20.glGetShaderInfoLog(s, 4096);
            GL20.glDeleteShader(s);
            throw new IOException(name + ": " + why.trim());
        }
        return s;
    }

    /** {@code inputs} are bound to attributes 0, 1, 2...; {@code captured} are written to a buffer instead of drawn. */
    static Prog program(String vsh, String fsh, String[] inputs, String... captured) throws IOException {
        int v = shader(GL20.GL_VERTEX_SHADER, vsh), f = fsh == null ? 0 : shader(GL20.GL_FRAGMENT_SHADER, fsh);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        if (f != 0) GL20.glAttachShader(p, f);
        for (int i = 0; i < inputs.length; i++) GL20.glBindAttribLocation(p, i, inputs[i]);
        if (captured.length > 0) GL30.glTransformFeedbackVaryings(p, captured, GL30.GL_INTERLEAVED_ATTRIBS);
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(v);
        if (f != 0) GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
            String why = GL20.glGetProgramInfoLog(p, 4096);
            GL20.glDeleteProgram(p);
            throw new IOException(vsh + "+" + fsh + ": " + why.trim());
        }
        return new Prog(p);
    }

    /** A program that fills the screen. */
    static Prog screen(String fsh) throws IOException {
        return program("screen.vsh", fsh, new String[0]);
    }

    // ------------------------------------------------------------------ pictures

    /** A picture to draw into, in high dynamic range: light in it may be brighter than white. */
    static final class Picture {
        final int tex, fbo, w, h;

        Picture(int w, int h, int format, int filter) {
            this.w = Math.max(1, w);
            this.h = Math.max(1, h);
            tex = GL11.glGenTextures();
            GlStateManager._bindTexture(tex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, this.w, this.h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
            fbo = GL30.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        }

        void draw() {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GlStateManager._viewport(0, 0, w, h);
        }

        void delete() {
            GL30.glDeleteFramebuffers(fbo);
            GlStateManager._deleteTexture(tex);
        }
    }

    static void bind(int unit, int texture) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(texture);
    }

    /** A buffer read as a list of numbers by a shader. */
    static void bindList(int unit, int texture) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, texture);
    }

    // ------------------------------------------------------------------ state

    private static final int[] OLD = new int[UNITS];
    private static int oldUnit, oldFbo;
    private static final int[] OLD_VIEW = new int[4];
    private static boolean oldBlend, oldDepth, oldCull, oldMask, oldScissor;
    private static int oldFunc;
    private static int blank;

    /** Puts the game's state away: after this nothing is blended, tested or culled, and there is no geometry of the game's bound. */
    static void begin() {
        BufferUploader.reset();
        oldUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        oldFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, OLD_VIEW);
        for (int i = 0; i < UNITS; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            OLD[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        oldBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        oldDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        oldCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        oldScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        oldMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        oldFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableScissorTest();
        GlStateManager._depthMask(false);
        GlStateManager._colorMask(true, true, true, true);
        if (blank == 0) blank = GL30.glGenVertexArrays();
        GlStateManager._glBindVertexArray(blank);
    }

    static void end() {
        GlStateManager._glUseProgram(0);
        GlStateManager._glBindVertexArray(0);
        for (int i = UNITS - 1; i >= 0; i--) {
            bind(i, OLD[i]);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
        }
        GlStateManager._activeTexture(oldUnit);
        if (oldBlend) GlStateManager._enableBlend();
        else GlStateManager._disableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        if (oldDepth) GlStateManager._enableDepthTest();
        else GlStateManager._disableDepthTest();
        if (oldCull) GlStateManager._enableCull();
        else GlStateManager._disableCull();
        if (oldScissor) GlStateManager._enableScissorTest();
        GlStateManager._depthFunc(oldFunc);
        GlStateManager._depthMask(oldMask);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, oldFbo);
        GlStateManager._viewport(OLD_VIEW[0], OLD_VIEW[1], OLD_VIEW[2], OLD_VIEW[3]);
        BufferUploader.reset();
    }

    /** Covers by alpha what is behind and adds the rest: light with no alpha only adds. */
    static void blend() {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    static void fill() {
        GlStateManager._glBindVertexArray(blank);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    static void blankArray() {
        GlStateManager._glBindVertexArray(blank);
    }
}
