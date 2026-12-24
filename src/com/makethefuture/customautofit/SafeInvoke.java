package com.makethefuture.customautofit;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Tiny reflection-free helper built on java.lang.invoke.MethodHandles.
 *
 * Starsector's ScriptClassLoader refuses to load java.lang.reflect.* (Method, Constructor, Field...) for mod
 * classes and throws "SecurityException: File access and reflection are not allowed to scripts." the moment
 * a mod class that references them is linked. MethodHandles are allowed and are what LunaLib / MagicLib use.
 * No class in this mod may import java.lang.reflect.*.
 */
final class SafeInvoke {

    private SafeInvoke() {
    }

    /** Public instance method handle (receiver is the first argument), or null if it does not exist. */
    static MethodHandle virtual(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
        try {
            return MethodHandles.publicLookup().findVirtual(owner, name, MethodType.methodType(returnType, params));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Public static method handle, or null if it does not exist. */
    static MethodHandle statik(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
        try {
            return MethodHandles.publicLookup().findStatic(owner, name, MethodType.methodType(returnType, params));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Public constructor handle, or null if it does not exist. */
    static MethodHandle constructor(Class<?> owner, Class<?>... params) {
        try {
            return MethodHandles.publicLookup().findConstructor(owner, MethodType.methodType(void.class, params));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Resolves a class by name WITHOUT initializing it, or null. */
    static Class<?> classOrNull(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Invokes a handle with the given arguments; returns null on any failure. */
    static Object call(MethodHandle handle, Object... args) {
        if (handle == null) return null;
        try {
            return handle.invokeWithArguments(args);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Looks up a public static (String, String) -> first-matching-return-type method, e.g. LunaSettings.getBoolean. */
    static MethodHandle staticStringString(Class<?> owner, String name, Class<?>... returnTypeCandidates) {
        for (Class<?> rt : returnTypeCandidates) {
            MethodHandle h = statik(owner, name, rt, String.class, String.class);
            if (h != null) return h;
        }
        return null;
    }
}
