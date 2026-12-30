package com.liteclient.mixin;

import com.liteclient.config.LitePackPinManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin {
    @Shadow @Final private Object zipFileAccess;
    @Shadow @Final private String prefix;
    @Shadow private String addPrefix(String path) { throw new AssertionError(); }

    @Unique
    private LitePackPinManager.InMemoryZip liteclient$mem() {
        return this.zipFileAccess instanceof SharedZipFileAccessAccessor acc
                ? LitePackPinManager.getInMemoryZip(acc.liteclient$getFile()) : null;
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
