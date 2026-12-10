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
        try {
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
        } catch (RuntimeException e) {
            // no RedisStash exists yet to own the client, so release its event-loop threads here
            redisClient.shutdown();
            throw e;
        }
    }

    public static RedisStash redisStashSingle(RedisProperties properties) {
        RedisClient redisClient = createClient(properties);
        try {
            StatefulRedisConnection<String, String> connection = redisClient.connect();

            RedisReactiveCommands<String, String> redisReactiveCommands =
                    connection.commands(RedisReactiveCommands.factory());

            return new RedisStash(redisReactiveCommands, properties.getExpireTime(), redisClient, connection);
        } catch (RuntimeException e) {
            // no RedisStash exists yet to own the client, so release its event-loop threads here
            redisClient.shutdown();
            throw e;
        }
    }

    private static RedisClient createClient(RedisProperties properties) {
        RedisClient redisClient = RedisClient.create(properties.getPrimaryURI());
        Duration timeout = properties.getTimeout();
        if (timeout != null && !timeout.isZero() && !timeout.isNegative()) {
            redisClient.setOptions(ClientOptions.builder()
                    .timeoutOptions(TimeoutOptions.enabled(timeout))
                    .build());
        }
        return redisClient;
    }
}
