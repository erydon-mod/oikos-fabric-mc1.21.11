package com.oliver.oikos.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.IntSupplier;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;

/** Allocate float storage on the GL backend used by this Iris release. */
public final class IrisTexture implements AutoCloseable {
    private int texture;

    IrisTexture(int internalFormat, int width, int height) {
        RenderSystem.assertOnRenderThread();
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        int buffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        try {
            texture = glGenTextures();
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, internalFormat, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
        } finally {
            glBindTexture(GL_TEXTURE_2D, previous);
            if (buffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
        }
    }

    public static boolean supportedBackend() {
        return RenderSystem.tryGetDevice() != null;
    }

    int id() { return texture; }

    static boolean add(Object holder, String name, IntSupplier image, boolean linear)
            throws ReflectiveOperationException {
        var api = Class.forName("net.irisshaders.iris.gl.sampler.SamplerHolder");
        var sampler = Class.forName("net.irisshaders.iris.gl.sampler.GlSampler");
        var filter = sampler.getField(linear ? "LINEAR" : "NEAREST").get(null);
        return (boolean) api.getMethod("addDynamicSampler", IntSupplier.class, sampler, String[].class)
                .invoke(holder, image, filter, new String[]{name});
    }

    @Override public void close() {
        if (texture != 0) glDeleteTextures(texture);
        texture = 0;
    }
}
