package io.ddd4j.quarkus.sample;

import io.netty.resolver.dns.DnsServerAddressStreamProviders;
import io.netty.resolver.dns.macos.MacOSDnsServerAddressStreamProvider;
import io.netty.util.internal.PlatformDependent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** 确认跨平台打包所需的原生库完整，并在 macOS 上验证 Netty 实际选择的解析器。 */
class NettyMacDnsTest {

    @Test
    void bothMacArchitecturesAreAvailableAndMacUsesNativeDns() {
        ClassLoader loader = getClass().getClassLoader();
        for (String arch : new String[]{"aarch_64", "x86_64"}) {
            String library = "META-INF/native/libnetty_resolver_dns_native_macos_" + arch + ".jnilib";
            assertNotNull(loader.getResource(library), library);
        }
        if (PlatformDependent.isOsx()) {
            MacOSDnsServerAddressStreamProvider.ensureAvailability();
            assertInstanceOf(MacOSDnsServerAddressStreamProvider.class,
                    DnsServerAddressStreamProviders.platformDefault());
        }
    }
}
