package io.ddd4j.quarkus.mq.ons;

import apache.rocketmq.v1.AckMessageRequest;
import apache.rocketmq.v1.AckMessageResponse;
import apache.rocketmq.v1.Address;
import apache.rocketmq.v1.AddressScheme;
import apache.rocketmq.v1.Assignment;
import apache.rocketmq.v1.Broker;
import apache.rocketmq.v1.Digest;
import apache.rocketmq.v1.DigestType;
import apache.rocketmq.v1.Endpoints;
import apache.rocketmq.v1.HeartbeatRequest;
import apache.rocketmq.v1.HeartbeatResponse;
import apache.rocketmq.v1.Message;
import apache.rocketmq.v1.MessagingServiceGrpc;
import apache.rocketmq.v1.NotifyClientTerminationRequest;
import apache.rocketmq.v1.NotifyClientTerminationResponse;
import apache.rocketmq.v1.Partition;
import apache.rocketmq.v1.Permission;
import apache.rocketmq.v1.PollCommandRequest;
import apache.rocketmq.v1.PollCommandResponse;
import apache.rocketmq.v1.QueryAssignmentRequest;
import apache.rocketmq.v1.QueryAssignmentResponse;
import apache.rocketmq.v1.QueryRouteRequest;
import apache.rocketmq.v1.QueryRouteResponse;
import apache.rocketmq.v1.ReceiveMessageRequest;
import apache.rocketmq.v1.ReceiveMessageResponse;
import apache.rocketmq.v1.Resource;
import apache.rocketmq.v1.ResponseCommon;
import apache.rocketmq.v1.SendMessageRequest;
import apache.rocketmq.v1.SendMessageResponse;
import com.aliyun.openservices.ons.shaded.com.google.rpc.Status;
import com.aliyun.openservices.ons.shaded.grpc.netty.NettyServerBuilder;
import com.aliyun.openservices.ons.shaded.io.grpc.Server;
import com.aliyun.openservices.ons.shaded.io.grpc.stub.StreamObserver;
import com.aliyun.openservices.ons.shaded.org.apache.rocketmq.utility.UtilAll;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.apache.rocketmq.client.consumer.DefaultMQPullConsumer;
import org.apache.rocketmq.client.consumer.PullResult;
import org.apache.rocketmq.client.consumer.PullStatus;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.message.MessageQueue;

import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 将 ONS 2.x 的 gRPC v1 单队列订单请求转给容器内的 RocketMQ。
 * 开源代理提供 v2。仅适配本用例的路由、投递和确认，消息体从真实队列读取，不模拟云端鉴权。
 */
final class OnsBrokerEndpoint extends MessagingServiceGrpc.MessagingServiceImplBase implements AutoCloseable {

    private static final ResponseCommon OK = ResponseCommon.newBuilder().setStatus(Status.getDefaultInstance()).build();
    private final DefaultMQProducer producer = new DefaultMQProducer("ddd4j-ons-publisher");
    private final DefaultMQPullConsumer consumer = new DefaultMQPullConsumer("ddd4j-it");
    private final CountDownLatch committed = new CountDownLatch(1);
    private final ConcurrentHashMap<String, StreamObserver<PollCommandResponse>> polls = new ConcurrentHashMap<>();
    private Server server;
    private MessageQueue queue;
    private long offset;
    private String pendingReceipt;

    String start(String nameserver, String topic) throws Exception {
        producer.setNamesrvAddr(nameserver);
        producer.setVipChannelEnabled(false);
        producer.start();
        queue = createQueue(topic);
        consumer.setNamesrvAddr(nameserver);
        consumer.setVipChannelEnabled(false);
        consumer.start();
        SelfSignedCertificate certificate = new SelfSignedCertificate("localhost");
        try {
            server = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", 0))
                    .useTransportSecurity(certificate.certificate(), certificate.privateKey())
                    .addService(this).build().start();
        } finally {
            certificate.delete();
        }
        return "127.0.0.1:" + server.getPort();
    }

    // namesrv 端口就绪时 broker 的默认路由可能还在注册。
    private MessageQueue createQueue(String topic) throws MQClientException, InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (true) {
            try {
                producer.createTopic("TBW102", topic, 1, Collections.emptyMap());
                return producer.fetchPublishMessageQueues(topic).get(0);
            } catch (MQClientException failure) {
                if (System.nanoTime() >= deadline) {
                    throw failure;
                }
                TimeUnit.MILLISECONDS.sleep(250);
            }
        }
    }

    private Partition partition(Resource topic) {
        if (!queue.getTopic().equals(topic.getName())) {
            throw new IllegalArgumentException("Unexpected topic " + topic.getName());
        }
        Endpoints endpoint = Endpoints.newBuilder().setScheme(AddressScheme.IPv4)
                .addAddresses(Address.newBuilder().setHost("127.0.0.1").setPort(server.getPort())).build();
        return Partition.newBuilder().setTopic(topic).setId(queue.getQueueId()).setPermission(Permission.READ_WRITE)
                .setBroker(Broker.newBuilder().setName(queue.getBrokerName()).setEndpoints(endpoint)).build();
    }

    @Override
    public void queryRoute(QueryRouteRequest request, StreamObserver<QueryRouteResponse> reply) {
        respond(reply, () -> QueryRouteResponse.newBuilder().setCommon(OK)
                .addPartitions(partition(request.getTopic())).build());
    }

    @Override
    public void queryAssignment(QueryAssignmentRequest request, StreamObserver<QueryAssignmentResponse> reply) {
        respond(reply, () -> QueryAssignmentResponse.newBuilder().setCommon(OK)
                .addAssignments(Assignment.newBuilder().setPartition(partition(request.getTopic()))).build());
    }

    @Override
    public void sendMessage(SendMessageRequest request, StreamObserver<SendMessageResponse> reply) {
        respond(reply, () -> {
            Message.Builder message = request.getMessage().toBuilder();
            String checksum = UtilAll.crc32CheckSum(message.getBody().toByteArray());
            message.getSystemAttributeBuilder().setBodyDigest(Digest.newBuilder()
                    .setType(DigestType.CRC32).setChecksum(checksum));
            SendResult result = producer.send(new org.apache.rocketmq.common.message.Message(
                    message.getTopic().getName(), message.getSystemAttribute().getTag(), message.build().toByteArray()), queue);
            if (result.getSendStatus() != SendStatus.SEND_OK) {
                throw new IllegalStateException("RocketMQ send failed " + result.getSendStatus());
            }
            return SendMessageResponse.newBuilder().setCommon(OK).setMessageId(result.getMsgId()).build();
        });
    }

    @Override
    public synchronized void receiveMessage(ReceiveMessageRequest request, StreamObserver<ReceiveMessageResponse> reply) {
        respond(reply, () -> {
            ReceiveMessageResponse.Builder response = ReceiveMessageResponse.newBuilder().setCommon(OK)
                    .setInvisibleDuration(request.getInvisibleDuration());
            if (Objects.isNull(pendingReceipt)) {
                PullResult result = consumer.pull(queue, request.getFilterExpression().getExpression(), offset, 1);
                if (result.getPullStatus() == PullStatus.FOUND) {
                    MessageExt record = result.getMsgFoundList().get(0);
                    Message.Builder message = Message.parseFrom(record.getBody()).toBuilder();
                    pendingReceipt = record.getMsgId();
                    message.getSystemAttributeBuilder().setReceiptHandle(pendingReceipt)
                            .setPartitionOffset(record.getQueueOffset()).setDeliveryAttempt(1);
                    response.addMessages(message);
                } else {
                    TimeUnit.MILLISECONDS.sleep(100);
                }
            }
            return response.build();
        });
    }

    @Override
    public synchronized void ackMessage(AckMessageRequest request, StreamObserver<AckMessageResponse> reply) {
        respond(reply, () -> {
            if (Objects.isNull(pendingReceipt) || !pendingReceipt.equals(request.getReceiptHandle())) {
                throw new IllegalStateException("Unexpected receipt");
            }
            consumer.updateConsumeOffset(queue, offset + 1);
            consumer.persist(queue);
            offset++;
            pendingReceipt = null;
            committed.countDown();
            return AckMessageResponse.newBuilder().setCommon(OK).build();
        });
    }

    boolean acknowledged() throws InterruptedException, MQClientException {
        return committed.await(5, TimeUnit.SECONDS) && consumer.fetchConsumeOffset(queue, true) == 1L;
    }

    @Override
    public void pollCommand(PollCommandRequest request, StreamObserver<PollCommandResponse> reply) {
        // 该端点没有管理指令。保持长轮询，收到对应客户端的退出通知后取消。
        polls.put(request.getClientId(), reply);
    }

    @Override
    public void heartbeat(HeartbeatRequest request, StreamObserver<HeartbeatResponse> reply) {
        respond(reply, () -> HeartbeatResponse.newBuilder().setCommon(OK).build());
    }

    @Override
    public void notifyClientTermination(NotifyClientTerminationRequest request,
                                        StreamObserver<NotifyClientTerminationResponse> reply) {
        StreamObserver<PollCommandResponse> poll = polls.remove(request.getClientId());
        if (Objects.nonNull(poll)) {
            poll.onError(com.aliyun.openservices.ons.shaded.io.grpc.Status.CANCELLED
                    .withDescription("ONS client terminated").asRuntimeException());
        }
        respond(reply, () -> NotifyClientTerminationResponse.newBuilder().setCommon(OK).build());
    }

    private static <T> void respond(StreamObserver<T> reply, Callable<T> response) {
        try {
            reply.onNext(response.call());
            reply.onCompleted();
        } catch (Exception failure) {
            if (failure instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            reply.onError(com.aliyun.openservices.ons.shaded.io.grpc.Status.INTERNAL
                    .withDescription(failure.getClass().getSimpleName()).withCause(failure).asRuntimeException());
        }
    }

    @Override
    public void close() {
        if (Objects.nonNull(server)) {
            server.shutdownNow();
        }
        consumer.shutdown();
        producer.shutdown();
    }
}
