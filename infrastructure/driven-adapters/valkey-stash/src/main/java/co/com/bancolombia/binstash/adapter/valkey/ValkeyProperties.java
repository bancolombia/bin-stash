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

        if (hasValue(this.password)) {
            ServerCredentials.ServerCredentialsBuilder credentials = ServerCredentials.builder()
                    .password(this.password);
            if (hasValue(this.username)) {
                credentials.username(this.username);
            }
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
        String entry = hostEntry.trim();
        String finalHost = entry;
        Integer portFromEntry = null;

        if (entry.startsWith("[")) {
            int closingBracket = entry.indexOf(']');
            if (closingBracket < 0) {
                throw new IllegalArgumentException("Invalid bracketed host address: " + hostEntry);
            }
            finalHost = entry.substring(1, closingBracket);
            String remainder = entry.substring(closingBracket + 1);
            if (!remainder.isEmpty()) {
                if (!remainder.startsWith(":")) {
                    throw new IllegalArgumentException("Invalid bracketed host address: " + hostEntry);
                }
                portFromEntry = parsePort(remainder.substring(1), hostEntry);
            }
        } else if (countColons(entry) == 1) {
            int separator = entry.lastIndexOf(':');
            finalHost = entry.substring(0, separator);
            portFromEntry = parsePort(entry.substring(separator + 1), hostEntry);
        } else if (countColons(entry) > 1) {
            finalHost = entry;
        }

        NodeAddress.NodeAddressBuilder builder = NodeAddress.builder().host(finalHost);
        Integer resolvedPort = portFromEntry != null ? portFromEntry : (this.port > 0 ? this.port : null);
        if (resolvedPort != null) {
            builder.port(resolvedPort);
        }
        return builder.build();
    }

    private static int countColons(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == ':') {
                count++;
            }
        }
        return count;
    }

    private static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }

    private static int parsePort(String portPart, String hostEntry) {
        if (portPart == null || portPart.isBlank()) {
            throw new IllegalArgumentException("Invalid host address, port is missing: " + hostEntry);
        }
        try {
            return Integer.parseInt(portPart.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid port in host address: " + hostEntry, e);
        }
    }
}
