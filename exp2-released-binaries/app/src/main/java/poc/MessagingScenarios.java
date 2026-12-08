package poc;

import static poc.Scenarios.add;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer.StreamMessageListenerContainerOptions;

/** Pub/Sub and stream listener containers. */
final class MessagingScenarios {

    static void register() {

        add("pubsub.listener-container", "RedisMessageListenerContainer with a channel and a pattern subscription",
                () -> Env.standalone(f -> pubSub(f, "poc.standalone")));

        add("stream.listener-container", "StreamMessageListenerContainer polling a stream", () -> Env.standalone(f -> {
            StringRedisTemplate t = new StringRedisTemplate(f);
            String k = Env.key("stream-container", "events");
            List<String> received = new CopyOnWriteArrayList<>();
            StreamMessageListenerContainerOptions<String, MapRecord<String, String, String>> options = StreamMessageListenerContainerOptions
                    .builder().pollTimeout(Duration.ofMillis(100)).build();
            StreamMessageListenerContainer<String, MapRecord<String, String, String>> container = StreamMessageListenerContainer
                    .create(f, options);
            try {
                container.receive(StreamOffset.fromStart(k), message -> received.add(message.getValue().get("n")));
                container.start();
                for (int i = 0; i < 3; i++) {
                    t.opsForStream().add(k, Map.of("n", Integer.toString(i)));
                }
                Check.eventually(5000, () -> received.size() == 3, "3 stream records delivered, got " + received);
                Check.eq(List.of("0", "1", "2"), List.copyOf(received), "records in order");
            } finally {
                container.stop();
            }
        }));
    }

    /** Subscribes to one channel and one pattern, publishes until both listeners saw their message. */
    static void pubSub(LettuceConnectionFactory f, String channelPrefix) throws Exception {
        StringRedisTemplate t = new StringRedisTemplate(f);
        List<String> onChannel = new CopyOnWriteArrayList<>();
        List<String> onPattern = new CopyOnWriteArrayList<>();
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(f);
        container.addMessageListener((message, pattern) -> onChannel.add(new String(message.getBody())),
                new ChannelTopic(channelPrefix + ".news"));
        container.addMessageListener((message, pattern) -> onPattern.add(new String(message.getChannel())),
                new PatternTopic(channelPrefix + ".events.*"));
        container.afterPropertiesSet();
        container.start();
        try {
            Check.eventually(5000, () -> {
                t.convertAndSend(channelPrefix + ".news", "hello");
                t.convertAndSend(channelPrefix + ".events.created", "x");
                return onChannel.contains("hello") && onPattern.contains(channelPrefix + ".events.created");
            }, "message on the channel and on the pattern, got " + onChannel + " / " + onPattern);
        } finally {
            container.stop();
            container.destroy();
        }
    }

    private MessagingScenarios() {
    }

}
