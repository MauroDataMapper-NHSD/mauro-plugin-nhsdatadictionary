package uk.nhs.datadictionary.github.client

import groovy.util.logging.Slf4j
import io.micronaut.scheduling.TaskExecutors
import io.micronaut.scheduling.annotation.ExecuteOn
import jakarta.inject.Singleton

import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

@Slf4j
@Singleton
class GitHubRepositoryService {

    static final String GITHUB_WEBSITE_FOLDER = "Website/"

    private final GitHubConfiguration config

    GitHubRepositoryService(GitHubConfiguration config) {
        this.config = config
    }

    @ExecuteOn(TaskExecutors.BLOCKING)
    Map<String, ByteArrayOutputStream> download() {
        String baseUrl = config.apiBaseUrl.replaceAll('/+$', '')
        String owner = URLEncoder.encode(config.org, StandardCharsets.UTF_8).replace('+', '%20')
        String repository = URLEncoder.encode(config.repo, StandardCharsets.UTF_8).replace('+', '%20')
        String ref = URLEncoder.encode(config.branch, StandardCharsets.UTF_8).replace('+', '%20')
        URL url = new URI("${baseUrl}/repos/${owner}/${repository}/zipball/${ref}").toURL()
        HttpURLConnection connection = (HttpURLConnection) url.openConnection()
        connection.requestMethod = "GET"
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 100_000
        connection.readTimeout = 600_000
        connection.setRequestProperty("Authorization", "token ${config.token}")
        connection.setRequestProperty("Accept", "application/vnd.github+json")

        log.info("GET GitHub archive: owner={}, repository={}, ref={}, thread={}",
            config.org, config.repo, config.branch, Thread.currentThread().name)
        try {
            int status = connection.responseCode
            log.info("GitHub archive GET returned HTTP {} from {} on thread {}",
                status, url.host, Thread.currentThread().name)
            if (status < HttpURLConnection.HTTP_OK || status >= HttpURLConnection.HTTP_MULT_CHOICE) {
                throw new IOException("GitHub archive GET failed: HTTP ${status} ${connection.responseMessage}")
            }

            byte[] archive = connection.inputStream.withCloseable { it.readAllBytes() }
            log.info("Downloaded GitHub archive ({} bytes)", archive.length)
            return zipStreamToMap(new ByteArrayInputStream(archive))
        } finally {
            connection.disconnect()
        }
    }

    static Map<String, ByteArrayOutputStream> zipStreamToMap(InputStream zipInput) {
        byte[] buffer = new byte[8192]
        Map<String, ByteArrayOutputStream> result = [:]  // LinkedHashMap in Groovy
        List<String> sampleEntries = []

        zipInput.withCloseable { input ->
            new ZipInputStream(input).withCloseable {zis ->
                ZipEntry entry
                while ((entry = zis.nextEntry) != null) {
                    if (!entry.directory) {
                        if (sampleEntries.size() < 5) {
                            sampleEntries << entry.name
                        }
                        String websitePath = pathUnderWebsiteFolder(entry.name)
                        if (websitePath != null) {
                            def baos = new ByteArrayOutputStream(
                                (entry.size > 0 && entry.size <= Integer.MAX_VALUE) ? (int) entry.size : 32
                            )
                            copyToBaos(zis, baos, buffer)
                            result[websitePath] = baos
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        if (result.isEmpty()) {
            log.warn("GitHub archive contained no files under {}/; sample entries: {}",
                GITHUB_WEBSITE_FOLDER, sampleEntries)
        }
        result
    }

    private static String pathUnderWebsiteFolder(String entryName) {
        String folderMarker = "/${GITHUB_WEBSITE_FOLDER}"
        int folderIndex = entryName.indexOf(folderMarker)
        if (folderIndex >= 0) {
            return entryName.substring(folderIndex + folderMarker.length())
        }
        if (entryName.startsWith(GITHUB_WEBSITE_FOLDER)) {
            return entryName.substring(GITHUB_WEBSITE_FOLDER.length())
        }
        return null
    }

    private static void copyToBaos(InputStream input, ByteArrayOutputStream out, byte[] buffer) {
        for (int read = input.read(buffer); read != -1; read = input.read(buffer)) {
            out.write(buffer, 0, read)
        }
    }


}