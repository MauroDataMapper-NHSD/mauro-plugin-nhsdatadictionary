package uk.nhs.datadictionary.github.client

import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Header
import io.micronaut.http.client.annotation.Client
import org.reactivestreams.Publisher

@Client("https://api.github.com")
interface GitHubClient {

    @Get("/repos/{owner}/{repo}/zipball/{ref}")
    Publisher<byte[]> downloadRepo(
        String owner,
        String repo,
        String ref,
        @Header("Authorization") String authorization)
}
