package uk.nhs.datadictionary.github.client

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import spock.lang.Specification
import spock.lang.Timeout

import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GitHubRepositoryServiceSpec extends Specification {

    @Timeout(10)
    void 'downloads and extracts website files from the archive URL'() {
        given:
        byte[] css = 'body { color: blue; }'.bytes
        byte[] zip = zip([
            'DataDictionaryPublication-012345/Website/css/site.css': css,
            'DataDictionaryPublication-master/README.md': 'ignored'.bytes
        ])
        AtomicReference<String> authorization = new AtomicReference<>()
        HttpServer server = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
        server.createContext('/repos/NHSDigital/DataDictionaryPublication/zipball/master') { HttpExchange exchange ->
            authorization.set(exchange.requestHeaders.getFirst('Authorization'))
            exchange.sendResponseHeaders(200, zip.length)
            exchange.responseBody.withCloseable { it.write(zip) }
        }
        server.start()
        GitHubConfiguration config = new GitHubConfiguration(
            org: 'NHSDigital',
            repo: 'DataDictionaryPublication',
            branch: 'master',
            token: 'test-token',
            apiBaseUrl: "http://127.0.0.1:${server.address.port}"
        )
        GitHubRepositoryService service = new GitHubRepositoryService(config)

        when:
        Map<String, ByteArrayOutputStream> content = service.download()

        then:
        content.keySet().contains('css/site.css')
        content['css/site.css'].toByteArray().toList() == css.toList()
        authorization.get() == 'token test-token'

        cleanup:
        server?.stop(0)
    }

    @Timeout(10)
    void 'reports a non-success response from the archive URL'() {
        given:
        HttpServer server = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
        server.createContext('/repos/nhs/dictionary/zipball/main') { HttpExchange exchange ->
            exchange.sendResponseHeaders(503, -1)
            exchange.close()
        }
        server.start()
        GitHubConfiguration config = new GitHubConfiguration(
            org: 'nhs',
            repo: 'dictionary',
            branch: 'main',
            token: 'test-token',
            apiBaseUrl: "http://127.0.0.1:${server.address.port}"
        )
        GitHubRepositoryService service = new GitHubRepositoryService(config)

        when:
        service.download()

        then:
        IOException failure = thrown()
        failure.message.contains('HTTP 503')

        cleanup:
        server?.stop(0)
    }

    private static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream()
        new ZipOutputStream(bytes).withCloseable { output ->
            files.each { String name, byte[] content ->
                output.putNextEntry(new ZipEntry(name))
                output.write(content)
                output.closeEntry()
            }
        }
        bytes.toByteArray()
    }
}
