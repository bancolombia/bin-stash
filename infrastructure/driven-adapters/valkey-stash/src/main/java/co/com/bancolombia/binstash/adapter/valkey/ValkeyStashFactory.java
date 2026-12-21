package co.com.bancolombia.binstash.adapter.valkey;

import glide.api.GlideClient;

import java.util.concurrent.CompletionException;

public class ValkeyStashFactory {

    private ValkeyStashFactory() {
    }

    public static ValkeyStash valkeyStash(ValkeyProperties valkeyProperties) {
        try {
            GlideClient glideClient = GlideClient.createClient(valkeyProperties.glideClientConfiguration()).join();
            return new ValkeyStash(glideClient, valkeyProperties.getExpireTime());
        } catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("Failed to create Valkey client", cause);
        }
    }
}
