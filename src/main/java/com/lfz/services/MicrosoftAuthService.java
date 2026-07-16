package com.lfz.services;

import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.step.java.JavaAuthManager;
import net.raphimc.minecraftauth.step.java.session.JavaSession;
import java.net.http.HttpClient;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class MicrosoftAuthService {

    public static class DeviceCodeInfo {
        public String url;
        public String code;
        public DeviceCodeInfo(String url, String code) {
            this.url = url;
            this.code = code;
        }
    }

    /**
     * Inicia el flujo de autenticación "Device Code" de Microsoft.
     * @param onDeviceCode Se llama cuando Microsoft nos da la URL y el Código (para mostrar al usuario).
     * @param onLogin Se llama cuando el usuario termina el login en su navegador.
     * @param onError Se llama si ocurre un error.
     */
    public static void loginWithDeviceCode(Consumer<DeviceCodeInfo> onDeviceCode, Consumer<JavaSession> onLogin, Consumer<Exception> onError) {
        CompletableFuture.runAsync(() -> {
            try {
                HttpClient httpClient = MinecraftAuth.createHttpClient();
                
                JavaAuthManager authManager = JavaAuthManager.create(httpClient)
                    .deviceCode(deviceCode -> {
                        onDeviceCode.accept(new DeviceCodeInfo(
                            deviceCode.getVerificationUri(),
                            deviceCode.getUserCode()
                        ));
                    })
                    .build();
                
                // Esto bloqueará el hilo hasta que el usuario se loguee en el navegador o caduque
                JavaSession session = (JavaSession) authManager.login();
                onLogin.accept(session);
                
            } catch (Exception e) {
                onError.accept(e);
            }
        });
    }
}
