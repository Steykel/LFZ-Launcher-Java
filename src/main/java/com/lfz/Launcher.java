package com.lfz;

public class Launcher {
    public static void main(String[] args) {
        // Al llamar al main desde una clase que NO extiende de Application,
        // evitamos el error de "JavaFX runtime components are missing" en VS Code.
        Main.main(args);
    }
}