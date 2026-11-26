package co.com.bancolombia.binstash.adapter.valkey;

import glide.api.models.configuration.GlideClientConfiguration;
import glide.api.models.configuration.NodeAddress;
import glide.api.models.configuration.ReadFrom;
import glide.api.models.configuration.ServerCredentials;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@NoArgsConstructor
@Getter
@Setter
public class ValkeyProperties {
    private String username;
    private String password;
    private String host;
    private String hostReplicas;
    private int port;
    private int database;
    private boolean useSsl;
    private int expireTime;

    public boolean isMasterReplica() {
        return this.hostReplicas != null && !this.hostReplicas.isEmpty();
    }

    // Leaved for compatibility because is public method
    public boolean isRbac() {
        return hasValue(this.username) && hasValue(this.password);
    }

    public List<NodeAddress> getAllNodeAddress(){
        List<NodeAddress> addresses = new ArrayList<>();
        addresses.add(toNodeAddress(this.host));
        if (isMasterReplica()) {
            Arrays.stream(this.hostReplicas.split(","))
                    .map(String::trim)
                    .filter(r -> !r.isEmpty())
                    .map(this::toNodeAddress)
                    .forEach(addresses::add);
        }
        return addresses;
    }
    public GlideClientConfiguration glideClientConfiguration(){
        GlideClientConfiguration.GlideClientConfigurationBuilder builder = GlideClientConfiguration.builder();
        if(isMasterReplica()){
            builder.readFrom(ReadFrom.PREFER_REPLICA);
        }

        ServerCredentials.ServerCredentialsBuilder credentials = ServerCredentials.builder();
        if (hasValue(this.password)) {
            credentials.password(this.password);
        }
        if (hasValue(this.username)){
            credentials.username(this.username);
        }
        if (hasValue(this.password) || hasValue(this.username)) {
            builder.credentials(credentials.build());
        }

        if (this.database > 0) {
            builder.databaseId(this.database);
        }
        builder.useTLS(this.useSsl);

        getAllNodeAddress().forEach(builder::address);
        return builder.build();
    }

    private NodeAddress toNodeAddress(String hostEntry) {
        String finalHost = hostEntry;
        int finalPort = this.port;

        if (hostEntry.contains(":")) {
            String[] parts = hostEntry.split(":");
            finalHost = parts[0];
            finalPort = Integer.parseInt(parts[1]);
        }

        return NodeAddress.builder()
                .host(finalHost)
                .port(finalPort)
                .build();
    }

    private static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }
}
