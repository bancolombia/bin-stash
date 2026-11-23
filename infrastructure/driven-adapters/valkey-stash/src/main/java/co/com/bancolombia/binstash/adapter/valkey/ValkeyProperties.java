package co.com.bancolombia.binstash.adapter.valkey;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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


}
