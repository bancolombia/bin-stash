package co.com.bancolombia.binstash.adapter.redis;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.ReadFrom;
import io.lettuce.core.RedisClient;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.masterreplica.MasterReplica;
import io.lettuce.core.masterreplica.StatefulRedisMasterReplicaConnection;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Duration;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class RedisStashFactory {

    public static RedisStash redisStash(RedisProperties properties) {
        if (properties.isMasterReplica()) {
            return redisStashMasterReplica(properties);
        } else {
            return redisStashSingle(properties);
        }
    }

    public static RedisStash redisStashMasterReplica(RedisProperties properties) {
        RedisClient redisClient = createClient(properties);

        StatefulRedisMasterReplicaConnection<String, String> primaryAndReplicaConnection = MasterReplica.connect(
                redisClient,
                StringCodec.UTF8,
                properties.getAllURIs()
        );

        primaryAndReplicaConnection.setReadFrom(ReadFrom.REPLICA);

        return new RedisStash(
                primaryAndReplicaConnection.commands(RedisReactiveCommands.factory()),
                properties.getExpireTime(),
                redisClient,
                primaryAndReplicaConnection
        );
    }

    public static RedisStash redisStashSingle(RedisProperties properties) {
        RedisClient redisClient = createClient(properties);
        StatefulRedisConnection<String, String> connection = redisClient.connect();

        RedisReactiveCommands<String, String> redisReactiveCommands =
                connection.commands(RedisReactiveCommands.factory());

        return new RedisStash(redisReactiveCommands, properties.getExpireTime(), redisClient, connection);
    }

    private static RedisClient createClient(RedisProperties properties) {
        RedisClient redisClient = RedisClient.create(properties.getPrimaryURI());
        if (properties.getTimeout() > 0) {
            redisClient.setOptions(ClientOptions.builder()
                    .timeoutOptions(TimeoutOptions.enabled(Duration.ofSeconds(properties.getTimeout())))
                    .build());
        }
        return redisClient;
    }
}
