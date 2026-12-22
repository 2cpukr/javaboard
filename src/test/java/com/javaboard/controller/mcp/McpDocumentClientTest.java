package com.javaboard.controller.mcp;

import com.javaboard.service.mcp.McpClientDocuments;
import com.javaboard.service.mcp.McpDocumentClients;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI apps known by a client ID metadata document (CIMD) instead of registering: the server says it takes them, reads
 * the document at the app's https client id (here a stand-in for the network), keeps a copy, and refuses documents
 * that do not name themselves or list other return addresses. Usernames start with "mcpd-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpDocumentClientTest extends McpTestSupport {

    private static final String CLIENT = "https://app.example.com/oauth/client.json";

    @Autowired
    private McpDocumentClients clients;

    @MockitoBean
    private McpClientDocuments documents;

    @BeforeAll
    void seed() {
        members(Map.of("mcpd-reader", "문서앱회원"));
    }

    @BeforeEach
    void network() {
        reset(documents);
    }

    private void serves(String url, String json) {
        when(documents.read(URI.create(url))).thenReturn(Optional.of(new McpClientDocuments.Document(json,
                Optional.of(Duration.ofHours(2)))));
    }

    private static String document(String clientId, String redirect) {
        return "{\"client_id\":\"" + clientId + "\",\"client_name\":\"문서 앱\",\"redirect_uris\":[\"" + redirect
                + "\"],\"token_endpoint_auth_method\":\"none\"}";
    }

    @Test
    void theServerSaysItTakesMetadataDocuments() throws Exception {
        open();
        var server = send(request("/.well-known/oauth-authorization-server").GET());
        assertThat((Boolean) JsonPath.read(server.body(), "$.client_id_metadata_document_supported")).isTrue();
    }

    @Test
    void anAppConnectsWithItsDocumentAddressAsClientId() throws Exception {
        open();
        serves(CLIENT, document(CLIENT, REDIRECT));
        var verifier = verifier();
        var member = member("mcpd-reader");
        var page = page(member, authorizePath(CLIENT, challenge(verifier), "s1"));
        assertThat(page).contains("문서 앱").contains("id=\"mcp-app-document\"").contains("app.example.com");
        var back = decide(member, CLIENT, challenge(verifier), "allow");
        var fields = new LinkedHashMap<String, String>();
        fields.put("grant_type", "authorization_code");
        fields.put("client_id", CLIENT);
        fields.put("code", query(back, "code"));
        fields.put("code_verifier", verifier);
        fields.put("redirect_uri", REDIRECT);
        var tokens = token(fields);
        assertThat(tokens.statusCode()).as(tokens.body()).isEqualTo(200);
        String access = JsonPath.read(tokens.body(), "$.access_token");
        assertThat(legacy(MEMBER, access, "initialize", "{}").statusCode()).isEqualTo(200);
        verify(documents, times(1)).read(any());
    }

    @Test
    void documentsThatDoNotMatchAreRefused() throws Exception {
        open();
        var other = "https://app.example.com/oauth/other.json";
        serves(other, document("https://evil.example.com/client.json", REDIRECT));
        var member = member("mcpd-reader");
        assertThat(get(member, authorizePath(other, challenge(verifier()), "s1")).statusCode()).isEqualTo(400);

        var local = "https://app.example.com/oauth/local.json";
        serves(local, document(local, "http://intranet.example.com/cb"));
        assertThat(get(member, authorizePath(local, challenge(verifier()), "s1")).statusCode()).isEqualTo(400);

        var registeredRedirect = "https://app.example.com/oauth/client2.json";
        serves(registeredRedirect, document(registeredRedirect, "https://other.example.com/cb"));
        assertThat(get(member, authorizePath(registeredRedirect, challenge(verifier()), "s1")).statusCode())
                .as("the redirect asked for is not in the document").isEqualTo(400);

        assertThat(get(member, authorizePath("https://127.0.0.1/client.json", challenge(verifier()), "s1")).statusCode())
                .isEqualTo(400);
    }

    @Test
    void anAddressWhoseReadsKeepFailingIsNotReadForAnyMore() {
        serves(CLIENT, document(CLIENT, REDIRECT));
        assertThat(clients.find(CLIENT, "203.0.113.77")).isPresent();
        reset(documents);
        for (int i = 0; i < 25; i++) {
            assertThat(clients.find("https://app.example.com/missing/" + i + ".json", "203.0.113.77")).isEmpty();
        }
        verify(documents, times(20)).read(any());
        assertThat(clients.find(CLIENT, "203.0.113.77")).as("a copy kept goes on working").isPresent();
        assertThat(clients.find("https://app.example.com/missing/0.json", "203.0.113.78")).isEmpty();
        verify(documents, times(21)).read(any());
    }
}
