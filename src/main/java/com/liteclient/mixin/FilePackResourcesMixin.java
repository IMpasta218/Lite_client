package com.liteclient.mixin;

import com.liteclient.config.LitePackPinManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin {
    @Shadow @Final private String prefix;
    @Shadow private String addPrefix(String path) { throw new AssertionError(); }
    @Unique private File liteclient$file;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void liteclient$captureFile(PackLocationInfo info, @Coerce Object access, String prefix, CallbackInfo ci) {
        if (access instanceof SharedZipFileAccessAccessor acc) {
            this.liteclient$file = acc.liteclient$getFile();
        }
    }

    @Unique
    private LitePackPinManager.InMemoryZip liteclient$mem() {
        return LitePackPinManager.getInMemoryZip(this.liteclient$file);
    }

    @Inject(method = "getResource(Ljava/lang/String;)Lnet/minecraft/server/packs/resources/IoSupplier;", at = @At("HEAD"), cancellable = true)
    private void liteclient$getResourceMem(String path, CallbackInfoReturnable<IoSupplier<InputStream>> cir) {
        LitePackPinManager.InMemoryZip mem = liteclient$mem();
        if (mem == null) return;
        String key = this.addPrefix(path);
        cir.setReturnValue(mem.has(key) ? () -> mem.open(key) : null);
    }

    @Inject(method = "getNamespaces", at = @At("HEAD"), cancellable = true)
    private void liteclient$getNamespacesMem(PackType type, CallbackInfoReturnable<Set<String>> cir) {
        LitePackPinManager.InMemoryZip mem = liteclient$mem();
        if (mem == null) return;
        String base = type.getDirectory() + "/";
        String pref = this.prefix.isEmpty() ? "" : (this.prefix.endsWith("/") ? this.prefix : this.prefix + "/");
        Set<String> out = new HashSet<>();
        for (String name : mem.getEntryNames()) {
            String rel = (!pref.isEmpty() && name.startsWith(pref)) ? name.substring(pref.length()) : (pref.isEmpty() ? name : null);
            if (rel == null) continue;
            String ns = FilePackResources.extractNamespace(base, rel);
            if (ns != null && !ns.isEmpty()) out.add(ns);
        }
        cir.setReturnValue(out);
    }

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void liteclient$listResourcesMem(PackType type, String namespace, String path, PackResources.ResourceOutput output, CallbackInfo ci) {
        LitePackPinManager.InMemoryZip mem = liteclient$mem();
        if (mem == null) return;
        String dir = this.addPrefix(type.getDirectory() + "/" + namespace + "/");
        String want = path.isEmpty() ? dir : (path.endsWith("/") ? dir + path : dir + path + "/");
        for (String name : mem.getEntryNames()) {
            if (!name.startsWith(want)) continue;
            Identifier id = Identifier.tryBuild(namespace, name.substring(dir.length()));
            if (id != null) { final String e = name; output.accept(id, () -> mem.open(e)); }
        }
        ci.cancel();
    }
}
