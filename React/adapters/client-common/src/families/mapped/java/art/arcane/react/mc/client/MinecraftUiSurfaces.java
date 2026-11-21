package art.arcane.react.mc.client;

import art.arcane.react.client.ui.ArraySurface;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Surfaces backed by dynamic textures. Pixels upload on the next draw after {@link UiSurface#markDirty()}. Past
 * {@link UiSurfaces#MAX_BYTES} of live surfaces, new ones are plain arrays that never draw.
 */
final class MinecraftUiSurfaces implements UiSurfaces {
    private final AtomicInteger counter = new AtomicInteger();
    private final AtomicLong liveBytes = new AtomicLong();
    private final Consumer<String> warn;
    private volatile boolean warned;

    MinecraftUiSurfaces(Consumer<String> warn) {
        this.warn = warn;
    }

    @Override
    public UiSurface create(int pixelWidth, int pixelHeight) {
        long bytes = 4L * Math.max(1, pixelWidth) * Math.max(1, pixelHeight);
        if (liveBytes.addAndGet(bytes) > MAX_BYTES) {
            liveBytes.addAndGet(-bytes);
            if (!warned) {
                warned = true;
                warn.accept("React UI surfaces reached " + (MAX_BYTES >> 20) + " MB; further surfaces are not drawn");
            }
            return new ArraySurface(pixelWidth, pixelHeight);
        }
        return new Surface(ResourceLocation.tryBuild("react", "ui/surface_" + counter.incrementAndGet()),
                Math.max(1, pixelWidth), Math.max(1, pixelHeight), bytes);
    }

    final class Surface implements UiSurface {
        private final ResourceLocation id;
        private final int width;
        private final int height;
        private final long bytes;
        private final int[] pixels;
        private DynamicTexture texture;
        private volatile boolean dirty;
        private boolean closed;

        private Surface(ResourceLocation id, int width, int height, long bytes) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.bytes = bytes;
            this.pixels = new int[width * height];
        }

        @Override
        public int[] pixels() {
            return pixels;
        }

        @Override
        public int pixelWidth() {
            return width;
        }

        @Override
        public int pixelHeight() {
            return height;
        }

        @Override
        public void markDirty() {
            dirty = true;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            liveBytes.addAndGet(-bytes);
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
            }
        }

        /** The texture to draw, uploading pending pixels first; null once closed. Render thread only. */
        ResourceLocation prepare() {
            if (closed) {
                return null;
            }
            if (texture == null) {
                texture = new DynamicTexture(new NativeImage(width, height, true));
                Minecraft.getInstance().getTextureManager().register(id, texture);
                dirty = true;
            }
            if (dirty) {
                dirty = false;
                NativeImage image = texture.getPixels();
                for (int y = 0; y < height; y++) {
                    int row = y * width;
                    for (int x = 0; x < width; x++) {
                        int argb = pixels[row + x];
                        image.setPixelRGBA(x, y, (argb & 0xFF00FF00) | ((argb >>> 16) & 0xFF) | ((argb & 0xFF) << 16));
                    }
                }
                texture.upload();
            }
            return id;
        }
    }
}
