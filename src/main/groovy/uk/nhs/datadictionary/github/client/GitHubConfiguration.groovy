package uk.nhs.datadictionary.github.client

import io.micronaut.context.annotation.ConfigurationProperties

@ConfigurationProperties("data-dictionary.github")
class GitHubConfiguration {
    String apiBaseUrl = "https://api.github.com"
    String token
    String org
    String repo
    String branch
}