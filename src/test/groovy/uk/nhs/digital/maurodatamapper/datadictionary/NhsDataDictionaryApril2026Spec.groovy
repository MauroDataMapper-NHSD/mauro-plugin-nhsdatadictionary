/*
 * Copyright 2020-2025 University of Oxford and NHS England
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * SPDX-License-Identifier: Apache-2.0
 */
package uk.nhs.digital.maurodatamapper.datadictionary

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import groovy.util.logging.Slf4j
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Property
import io.micronaut.http.MediaType
import io.micronaut.http.client.multipart.MultipartBody
import io.micronaut.test.extensions.spock.annotation.MicronautTest
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.maurodata.api.folder.FolderApi
import org.maurodata.domain.datamodel.DataClass
import org.maurodata.domain.datamodel.DataModel
import org.maurodata.domain.datamodel.DataModelService
import org.maurodata.domain.folder.Folder
import org.maurodata.domain.model.Model
import org.maurodata.domain.model.ModelItem
import org.maurodata.domain.terminology.CodeSet
import org.maurodata.domain.terminology.CodeSetService
import org.maurodata.domain.terminology.Terminology
import org.maurodata.domain.terminology.TerminologyService
import org.maurodata.plugin.importer.FileParameter
import spock.lang.Ignore
import spock.lang.Shared
import spock.lang.Specification
import uk.nhs.datadictionary.DataDictionaryImportParameters
import uk.nhs.datadictionary.NhsDDElement
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.NhsDataDictionaryImporter
import uk.nhs.datadictionary.controllers.NhsDataDictionaryController
import uk.nhs.datadictionary.integritychecks.IntegrityCheck
import uk.nhs.datadictionary.services.NhsDataDictionaryService
import uk.nhs.datadictionary.services.TestingService

import java.nio.file.Files
import java.nio.file.Path

import static org.junit.Assert.assertEquals
import static org.junit.Assert.assertNotNull
import static org.junit.Assert.assertTrue

/**
 * To run this against a PG db you need to alter the old-application-secured.yml file.
 * The block at the end inside environments needs to be altered to
 * <pre>
 *     test:
 #        spring.flyway.enabled: false
 #        maurodatamapper:
 #            authority:
 #                name: 'Test Authority'
 #                url: 'http://localhost'
 #        database:
 #            name: 'nhsdd'
 #            creation: 'CREATE SCHEMA IF NOT EXISTS CORE\;CREATE SCHEMA IF NOT EXISTS DATAMODEL\;CREATE SCHEMA IF NOT EXISTS TERMINOLOGY'
 dataSource:
 driverClassName: org.postgresql.Driver
 dialect: org.hibernate.dialect.PostgreSQL10Dialect
 username: maurodatamapper
 password: MauroDataMapper1234
 dbCreate: none
 url: 'jdbc:postgresql://${database.host}:${database.port}/${database.name}'
 * </pre>
 *
 * You can then use {@code UUID releaseId = VersionedFolder.by().id().get()} to get a pre-loaded ingest rather than loading a clean ingest
 *
 * @since 14/12/2021
 */
@Slf4j
@MicronautTest(startApplication = true, environments = ['secured'])
@Property(name = "datasources.default.driver-class-name",
    value = "org.testcontainers.jdbc.ContainerDatabaseDriver")
@Property(name = "datasources.default.url",
    value = "jdbc:tc:postgresql:16-alpine:///db")
@Singleton
//@Property(name = "datasources.default.driver-class-name",
//    value = "org.testcontainers.jdbc.ContainerDatabaseDriver")
//@Property(name = "datasources.default.url",
//    value = "jdbc:tc:postgresql:16-alpine:///db")
//@Ignore("Ingest of older version of Data Dictionary takes too long to test. Keep just in case but skip running these tests.")
class NhsDataDictionaryApril2026Spec extends Specification {

//    @Inject
//    BeanContext beanContext

    @Inject
    ApplicationContext applicationContext

    @Inject
    NhsDataDictionaryService nhsDataDictionaryService

    @Inject
    @Shared
    NhsDataDictionaryImporter nhsDataDictionaryImporter

    @Shared
    byte[] xmlBytes = new byte[60000000]

    @Shared
    Folder nov2025

    void setupSpec() {
        nov2025 = importDD("datadictionary_november2025_old_removed.xml")
        //nov2025 = importDD("CR1943_removed.xml")
    }


    Folder importDD(String filename) {
        this.class.getClassLoader().getResourceAsStream("april2026/" + filename).withStream {stream ->
            xmlBytes = stream.readAllBytes()
        }
        DataDictionaryImportParameters dataDictionaryImportParameters = new DataDictionaryImportParameters()
        dataDictionaryImportParameters.importFile = new FileParameter(filename, 'application/xml', xmlBytes)

        List<Folder> folders = nhsDataDictionaryImporter.importDomain(dataDictionaryImportParameters)
        return folders.first()

    }


    void 'I00 : test xml ingest of April 2026'() {
        when:
            System.err.println("Hello, World!")

        then:
        nov2025.childFolders[1].childFolders[2].codeSets.find {it.label == "CHILDHOOD IMMUNISATION TYPE (COVER HEPATITIS B SURFACE ANTIGEN POSITIVE MOTHER)"}.terms.size() == 3

    }

}
