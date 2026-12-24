package com.liteclient.mixin;

import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;

@Mixin(FolderRepositorySource.class)
public abstract class SubfolderPacksMixin {
    private static final ThreadLocal<Integer> LITE_DEPTH = ThreadLocal.withInitial(() -> 0);

    @Inject(method = "discoverPacks", at = @At("TAIL"))
    private static void liteclient$discoverSubfolderPacks(
            Path folder, DirectoryValidator validator,
            BiConsumer<Path, Pack.ResourcesSupplier> consumer, CallbackInfo ci
    ) {
        int depth = LITE_DEPTH.get();
        if (depth >= 3 || folder == null || !Files.isDirectory(folder)) return;
        LITE_DEPTH.set(depth + 1);
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            for (Path sub : stream) {
                if (!Files.isDirectory(sub) || Files.isSymbolicLink(sub)) continue;
                String name = sub.getFileName() == null ? "" : sub.getFileName().toString();
                if (name.isEmpty() || name.startsWith(".")) continue;
                if (Files.exists(sub.resolve("pack.mcmeta"))) continue;
                try {
                    FolderRepositorySource.discoverPacks(sub, validator, consumer);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {
        } finally {
            LITE_DEPTH.set(depth);
        }
    }
}
