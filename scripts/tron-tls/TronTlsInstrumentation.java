package com.profpay.verification;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Bundle;
import android.os.Process;
import com.profpay.core.tron.network.TronNode;
import com.profpay.core.tron.network.TronNodeManager;
import com.profpay.core.tron.network.TrustedSolidityRpc;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ForwardingClientCallListener;
import io.grpc.Grpc;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import javax.net.ssl.SSLSession;
import org.tron.trident.api.GrpcAPI;
import org.tron.trident.core.ApiWrapper;
import org.tron.trident.proto.Response;

public final class TronTlsInstrumentation extends Instrumentation {
    private static final String APP = "com.profpay.wallet.verification";
    private static final String FULL = "tron-grpc.profpay.me:443";
    private static final String SOLIDITY = "tron-solidity.profpay.me:443";
    private static final GrpcAPI.EmptyMessage EMPTY = GrpcAPI.EmptyMessage.getDefaultInstance();

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();

        try {
            Context target = getTargetContext();
            check(APP.equals(target.getPackageName()), "Unexpected target package");
            check(APP.equals(Application.getProcessName()), "Unexpected Android process");
            check((target.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0,
                "The target is debuggable");
            check(target.getClassLoader().loadClass(TronNode.class.getName()) == TronNode.class,
                "TRON factory did not load from the target app");
            result.putString("process", Application.getProcessName());
            result.putInt("pid", Process.myPid());

            TronNodeManager.INSTANCE.executeOnce(node -> {
                check(FULL.equals(node.getGrpc()), "Unexpected FullNode");
                check(SOLIDITY.equals(node.getSolidityGrpc()), "Unexpected Solidity node");

                ApiWrapper api = node.client$tron(null, 8_000);
                try {
                    recordBlock(result, "Wallet", FULL, observer ->
                        api.blockingStub.withInterceptors(observer).getNowBlock2(EMPTY));
                    recordBlock(result, "WalletSolidity", SOLIDITY, observer ->
                        api.blockingStubSolidity.withInterceptors(observer).getNowBlock2(EMPTY));
                } finally {
                    api.close();
                }
                return null;
            });

            recordBlock(result, "TrustedSolidityRpc", SOLIDITY, observer ->
                TrustedSolidityRpc.Companion.getConfigured().read(stub -> {
                    check(SOLIDITY.equals(stub.getChannel().authority()), "Unexpected trusted Solidity authority");
                    return stub.withInterceptors(observer).getNowBlock2(EMPTY);
                }));
            result.putString("wallet_tls", "PASS");
            finish(Activity.RESULT_OK, result);
        } catch (Exception | LinkageError failure) {
            result.putString("wallet_tls", "FAIL");
            result.putString("error", android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private static void recordBlock(
        Bundle result, String method, String authority, Function<ClientInterceptor, Response.BlockExtention> read
    ) {
        AtomicReference<SSLSession> session = new AtomicReference<>();
        ClientInterceptor observer = new ClientInterceptor() {
            @Override
            public <Req, Resp> ClientCall<Req, Resp> interceptCall(
                MethodDescriptor<Req, Resp> descriptor, CallOptions options, Channel next
            ) {
                check(authority.equals(next.authority()), "Unexpected gRPC authority");
                ClientCall<Req, Resp> call = next.newCall(descriptor, options);

                return new ForwardingClientCall.SimpleForwardingClientCall<>(call) {
                    @Override
                    public void start(Listener<Resp> listener, Metadata headers) {
                        super.start(new ForwardingClientCallListener.SimpleForwardingClientCallListener<>(listener) {
                            @Override
                            public void onHeaders(Metadata responseHeaders) {
                                session.set(call.getAttributes().get(Grpc.TRANSPORT_ATTR_SSL_SESSION));
                                super.onHeaders(responseHeaders);
                            }
                        }, headers);
                    }
                };
            }
        };

        Response.BlockExtention response = read.apply(observer);
        check(response != null, method + " returned no block");
        long height = response.getBlockHeader().getRawData().getNumber();
        check(height > 0, method + " returned an invalid height");

        SSLSession verified = session.get();
        check(verified != null, method + " has no TLS session");
        check(authority.equals(verified.getPeerHost() + ":" + verified.getPeerPort()),
            method + " used another TLS endpoint");
        result.putString(method, authority + " " + verified.getProtocol() + " block=" + height);
    }

    private static void check(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }
}
