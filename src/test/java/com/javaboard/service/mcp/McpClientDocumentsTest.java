package com.javaboard.service.mcp;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;

/** Which client ID metadata document addresses the server will read, and which network addresses it will call. */
class McpClientDocumentsTest {

    @Test
    void onlyPlainHttpsAddressesWithAPathAreRead() {
        assertThat(McpClientDocuments.checkedAddress("https://app.example.com/oauth/client.json")).isPresent();
        for (var refused : new String[]{"http://app.example.com/client.json", "https://app.example.com",
                "https://app.example.com/", "https://app.example.com:8443/client.json",
                "https://user@app.example.com/client.json", "https://app.example.com/client.json?x=1",
                "https://app.example.com/client.json#top", "https://127.0.0.1/client.json",
                "https://[::1]/client.json", "https://localhost/client.json", "https://intranet/client.json",
                "https://app.localhost/client.json", "https://app.example.com/a/../client.json",
                "https://app.example.com/" + "a".repeat(260), null}) {
            assertThat(McpClientDocuments.checkedAddress(refused)).as(String.valueOf(refused)).isEmpty();
        }
    }

    @Test
    void privateAndSpecialNetworksAreNeverCalled() throws Exception {
        for (var refused : new String[]{"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.132", "169.254.169.254",
                "100.64.0.1", "0.0.0.0", "224.0.0.1", "198.18.0.1", "::1", "fd00::1", "fe80::1"}) {
            assertThat(McpClientDocuments.publicAddress(InetAddress.getByName(refused))).as(refused).isFalse();
        }
        for (var allowed : new String[]{"8.8.8.8", "203.0.113.5", "2606:4700::1111"}) {
            assertThat(McpClientDocuments.publicAddress(InetAddress.getByName(allowed))).as(allowed).isTrue();
        }
    }

    @Test
    void readsNothingWhenJavaDoesNotKeepLookedUpAddresses() {
        assertThat(McpClientDocuments.keepsCheckedAddresses()).isTrue();
        System.setProperty("sun.net.inetaddr.ttl", "0");
        try {
            assertThat(McpClientDocuments.keepsCheckedAddresses()).isFalse();
            assertThat(new McpClientDocuments().read(java.net.URI.create("https://app.example.com/client.json"))).isEmpty();
        } finally {
            System.clearProperty("sun.net.inetaddr.ttl");
        }
    }
}
