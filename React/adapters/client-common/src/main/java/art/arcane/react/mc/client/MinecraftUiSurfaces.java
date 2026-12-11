package art.arcane.react.mc.client;

import art.arcane.react.client.ui.ArraySurface;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Surfaces backed by external textures. Pixels upload on the next draw after {@link UiSurface#markDirty()}. Past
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
        return new Surface(Identifier.fromNamespaceAndPath("react", "ui/surface_" + counter.incrementAndGet()),
                Math.max(1, pixelWidth), Math.max(1, pixelHeight), bytes);
    }

    final class Surface implements UiSurface {
        private final Identifier id;
        private final int width;
        private final int height;
        private final long bytes;
        private final int[] pixels;
        private NativeImage image;
        private TextureResources texture;
        private volatile boolean dirty;
        private boolean closed;

        private Surface(Identifier id, int width, int height, long bytes) {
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
                texture.close();
                texture = null;
                image.close();
                image = null;
            }
        }

        /** The texture to draw, uploading pending pixels first; null once closed. Render thread only. */
        Identifier prepare() {
            if (closed) {
                return null;
            }
            if (texture == null) {
                image = new NativeImage(width, height, true);
                texture = TextureResources.from2dImage(id::toString, image);
                Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
                dirty = true;
            }
            if (dirty) {
                dirty = false;
                for (int y = 0; y < height; y++) {
                    int row = y * width;
                    for (int x = 0; x < width; x++) {
                        image.setPixel(x, y, pixels[row + x]);
                    }
                }
                image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
            }
            return id;
        }
    }
}
