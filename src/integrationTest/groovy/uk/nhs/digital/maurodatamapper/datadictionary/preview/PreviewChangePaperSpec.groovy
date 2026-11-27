package uk.nhs.digital.maurodatamapper.datadictionary.preview

import groovy.util.logging.Slf4j
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Property
import io.micronaut.http.MediaType
import io.micronaut.http.client.multipart.MultipartBody
import io.micronaut.test.extensions.spock.annotation.MicronautTest
import jakarta.inject.Inject
import org.maurodata.api.folder.FolderApi
import org.maurodata.api.folder.VersionedFolderApi
import org.maurodata.api.model.ModelVersionedRefDTO
import org.maurodata.domain.folder.Folder
import org.maurodata.domain.model.Model
import org.maurodata.domain.model.version.CreateNewVersionData
import org.maurodata.plugin.importer.FileParameter
import org.maurodata.web.ListResponse
import spock.lang.Shared
import spock.lang.Specification
import uk.nhs.datadictionary.DataDictionaryImportParameters
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.NhsDataDictionaryImporter
import uk.nhs.datadictionary.NhsDataDictionaryWebsiteExporter
import uk.nhs.datadictionary.api.NhsDataDictionaryApi
import uk.nhs.datadictionary.publish.DaisyDiffHelper
import uk.nhs.datadictionary.publish.changePaper.ChangePaper
import uk.nhs.datadictionary.publish.changePaper.ChangePaperPdfUtility
import uk.nhs.datadictionary.services.DataDictionaryComponentService
import uk.nhs.datadictionary.services.NhsDataDictionaryService

import java.nio.file.Files
import java.nio.file.Path

@Slf4j
@MicronautTest(startApplication = true, environments = ['secured'])
@Property(name = "datasources.default.driver-class-name",
    value = "org.testcontainers.jdbc.ContainerDatabaseDriver")
@Property(name = "datasources.default.url",
    value = "jdbc:tc:postgresql:16-alpine:///db")
class PreviewChangePaperSpec  extends Specification {

    @Inject
    @Shared
    NhsDataDictionaryImporter nhsDataDictionaryImporter

    @Inject
    @Shared
    NhsDataDictionaryService nhsDataDictionaryService

    @Inject
    @Shared
    NhsDataDictionaryWebsiteExporter nhsDataDictionaryWebsiteExporter

    @Inject
    @Shared
    FolderApi folderApi

    @Inject
    @Shared
    VersionedFolderApi versionedFolderApi

    @Inject
    @Shared
    NhsDataDictionaryApi nhsDataDictionaryAPI


    @Shared
    byte[] xmlBytes = new byte[60000000]

    @Shared
    DataDictionaryImportParameters dataDictionaryImportParameters

    @Shared UUID rootId
    @Shared UUID branchId
    @Shared UUID branch2Id



    void setupSpec() {
        this.class.getClassLoader().getResourceAsStream("datadictionary_november2025.xml").withStream {stream ->
            xmlBytes = stream.readAllBytes()
        }
        dataDictionaryImportParameters = new DataDictionaryImportParameters()
        dataDictionaryImportParameters.importFile = new FileParameter('datadictionary_november2025.xml', 'application/xml', xmlBytes)
        MultipartBody importRequest = MultipartBody.builder()
        //  .addPart('folderId', folderId.toString()) // Should now be optional
            .addPart('importFile', 'file.json', MediaType.APPLICATION_XML_TYPE, xmlBytes)
            .build()

        ListResponse<Folder> folders = folderApi.importModel(
            importRequest,
            nhsDataDictionaryImporter.namespace,
            nhsDataDictionaryImporter.name,
            nhsDataDictionaryImporter.version)

        rootId = folders.items.get(0).id
        CreateNewVersionData createNewVersionData = new CreateNewVersionData(
            label: folders.items.get(0).label,
            branchName: Model.DEFAULT_BRANCH_NAME
        )
        Folder branchFolder = versionedFolderApi.createNewBranchModelVersion(rootId, createNewVersionData)
        branchId = branchFolder.id

        this.class.getClassLoader().getResourceAsStream("1915.xml").withStream {stream ->
            xmlBytes = stream.readAllBytes()
        }
        dataDictionaryImportParameters = new DataDictionaryImportParameters()
        dataDictionaryImportParameters.prevVersion = rootId
        dataDictionaryImportParameters.importFile = new FileParameter('1915.xml', 'application/xml', xmlBytes)
        importRequest = MultipartBody.builder()
        //  .addPart('folderId', folderId.toString()) // Should now be optional
            .addPart('importFile', 'file.json', MediaType.APPLICATION_XML_TYPE, xmlBytes)
            .build()

        folders = folderApi.importModel(
            importRequest,
            nhsDataDictionaryImporter.namespace,
            nhsDataDictionaryImporter.name,
            nhsDataDictionaryImporter.version)

        branch2Id = folders.items.get(0).id

    }

    void "Test Change Paper is initially empty"() {
        when:

        NhsDataDictionary thisDataDictionary = nhsDataDictionaryService.buildDataDictionary(rootId)
        NhsDataDictionary previousDataDictionary = nhsDataDictionaryService.buildDataDictionary(branchId)

        ChangePaper changePaper = new ChangePaper(
            thisDataDictionary,
            previousDataDictionary,
            false)
        then:
            changePaper.stereotypedChanges.every {
                it.changedItems.size() == 0
            }
    }

    void "Test against an actual CR"() {
        when:

        NhsDataDictionary thisDataDictionary = nhsDataDictionaryService.buildDataDictionary(rootId)
        NhsDataDictionary previousDataDictionary = nhsDataDictionaryService.buildDataDictionary(branch2Id)

        Path outputPath = Files.createTempDirectory('changePaper')

        ChangePaperPdfUtility.generateChangePaper(thisDataDictionary, previousDataDictionary, outputPath, false)

        ChangePaper changePaper = new ChangePaper(
            thisDataDictionary,
            previousDataDictionary,
            false)
        then:
        changePaper.stereotypedChanges.every {
            it.changedItems.size() == 0
        }
    }




}
