package co.com.bancolombia.binstash.adapter.valkey;

import glide.api.models.configuration.GlideClientConfiguration;
import glide.api.models.configuration.NodeAddress;
import glide.api.models.configuration.ReadFrom;
import glide.api.models.configuration.ServerCredentials;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ValkeyPropertiesTest {

    private ValkeyProperties buildBase() {
        ValkeyProperties props = new ValkeyProperties();
        props.setHost("localhost");
        props.setPort(6379);
        return props;
    }

    @Test
    void shouldNotBeMasterReplicaWhenHostReplicasIsNull() {
        assertFalse(buildBase().isMasterReplica());
    }

    @Test
    void shouldNotBeMasterReplicaWhenHostReplicasIsEmpty() {
        ValkeyProperties props = buildBase();
        props.setHostReplicas("");
        assertFalse(props.isMasterReplica());
    }

    @Test
    void shouldBeMasterReplicaWhenHostReplicasHasValue() {
        ValkeyProperties props = buildBase();
        props.setHostReplicas("replica1:6380");
        assertTrue(props.isMasterReplica());
    }

    @Test
    void shouldReturnOnlyPrimaryAddressWhenNotMasterReplica() {
        List<NodeAddress> addresses = buildBase().getAllNodeAddress();

        assertEquals(1, addresses.size());
        assertEquals("localhost", addresses.get(0).getHost());
        assertEquals(6379, addresses.get(0).getPort());
    }

    @Test
    void shouldReturnPrimaryFirstFollowedByReplicasWhenMasterReplica() {
        ValkeyProperties props = buildBase();
        props.setHostReplicas("replica1:6380, replica2:6381");

        List<NodeAddress> addresses = props.getAllNodeAddress();

        assertEquals(3, addresses.size());
        assertEquals("localhost", addresses.get(0).getHost());
        assertEquals(6379, addresses.get(0).getPort());
        assertEquals("replica1", addresses.get(1).getHost());
        assertEquals(6380, addresses.get(1).getPort());
        assertEquals("replica2", addresses.get(2).getHost());
        assertEquals(6381, addresses.get(2).getPort());
    }

    @Test
    void shouldUsePortFromHostWhenHostContainsColon() {
        ValkeyProperties props = buildBase();
        props.setHost("myhost:7000");

        NodeAddress address = props.getAllNodeAddress().get(0);

        assertEquals("myhost", address.getHost());
        assertEquals(7000, address.getPort());
    }

    @Test
    void shouldThrowWhenPortInHostIsNotNumeric() {
        ValkeyProperties props = buildBase();
        props.setHost("myhost:notaport");

        assertThrows(IllegalArgumentException.class, props::getAllNodeAddress);
    }

    @Test
    void shouldThrowWhenHostEndsWithColonWithoutPort() {
        ValkeyProperties props = buildBase();
        props.setHost("myhost:");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, props::getAllNodeAddress);
        assertTrue(error.getMessage().contains("myhost:"));
    }

    @Test
    void shouldParseBracketedIpv6WithPort() {
        ValkeyProperties props = buildBase();
        props.setHost("[::1]:6380");
        props.setPort(6379);

        NodeAddress address = props.getAllNodeAddress().get(0);

        assertEquals("::1", address.getHost());
        assertEquals(6380, address.getPort());
    }

    @Test
    void shouldTreatUnbracketedIpv6AsHostWithoutEmbeddedPort() {
        ValkeyProperties props = buildBase();
        props.setHost("::1");
        props.setPort(6379);

        NodeAddress address = props.getAllNodeAddress().get(0);

        assertEquals("::1", address.getHost());
        assertEquals(6379, address.getPort());
    }

    @Test
    void shouldUseGlideDefaultPortWhenPropertyPortIsZero() {
        ValkeyProperties props = buildBase();
        props.setHost("valkey.example");
        props.setPort(0);

        NodeAddress address = props.getAllNodeAddress().get(0);

        assertEquals("valkey.example", address.getHost());
        assertEquals(NodeAddress.DEFAULT_PORT, address.getPort());
    }

    @Test
    void shouldParseIpv6ReplicaInHostReplicas() {
        ValkeyProperties props = buildBase();
        props.setHostReplicas("[::1]:6380, ::1");

        List<NodeAddress> addresses = props.getAllNodeAddress();

        assertEquals(3, addresses.size());
        assertEquals("::1", addresses.get(1).getHost());
        assertEquals(6380, addresses.get(1).getPort());
        assertEquals("::1", addresses.get(2).getHost());
        assertEquals(6379, addresses.get(2).getPort());
    }

    @Test
    void shouldBuildGlideClientConfigurationWithReadFromReplicaWhenMasterReplica() {
        ValkeyProperties props = buildBase();
        props.setHostReplicas("replica1:6380");
        props.setDatabase(2);
        props.setUseSsl(true);
        props.setUsername("user");
        props.setPassword("secret");

        GlideClientConfiguration config = props.glideClientConfiguration();

        assertEquals(ReadFrom.PREFER_REPLICA, config.getReadFrom());
        assertTrue(config.isUseTLS());
        assertEquals(2, config.getDatabaseId());
        assertEquals(2, config.getAddresses().size());

        ServerCredentials credentials = config.getCredentials();
        assertEquals("user", credentials.getUsername());
        assertEquals("secret", credentials.getPassword());
    }

    @Test
    void shouldBuildGlideClientConfigurationWithoutOptionalFields() {
        GlideClientConfiguration config = buildBase().glideClientConfiguration();

        assertEquals(1, config.getAddresses().size());
        assertFalse(config.isUseTLS());
        assertNull(config.getDatabaseId());
        assertNull(config.getCredentials());
    }

    @Test
    void shouldApplyPasswordOnlyWhenUsernameMissing() {
        ValkeyProperties props = buildBase();
        props.setPassword("secret");

        ServerCredentials credentials = props.glideClientConfiguration().getCredentials();

        assertEquals("secret", credentials.getPassword());
        assertNull(credentials.getUsername());
    }

    @Test
    void shouldNotSetCredentialsWhenOnlyUsernameIsPresent() {
        ValkeyProperties props = buildBase();
        props.setUsername("user");

        GlideClientConfiguration config = props.glideClientConfiguration();

        assertNull(config.getCredentials());
    }
}