package uk.nhs.digital.maurodatamapper.datadictionary

import io.micronaut.http.MediaType
import io.micronaut.http.client.multipart.MultipartBody
import jakarta.inject.Inject
import org.maurodata.domain.folder.Folder
import org.maurodata.domain.model.Model
import org.maurodata.domain.model.version.CreateNewVersionData
import org.maurodata.plugin.importer.FileImportParameters
import org.maurodata.plugin.importer.FileParameter
import org.maurodata.plugin.importer.json.JsonFolderImporterPlugin
import org.maurodata.web.ListResponse
import spock.lang.Shared
import spock.lang.Specification
import uk.nhs.datadictionary.api.NhsDataDictionaryApi

class DictionaryIntegrationSpec extends Specification {

    @Inject
    @Shared
    JsonFolderImporterPlugin jsonFolderImporterPlugin

    @Shared UUID rootId
    @Shared UUID branchId
    @Shared String folderLabel

    @Inject NhsDataDictionaryApi nhsDataDictionaryAPI


    final static String dataFileName = 'nhs_data_dictionary_20261127T113516.json'

   static File testData(String path) {
        new File(System.getProperty('test.data.dir'), path)
    }

    UUID ingestBranch() {
        File ingestFile = testData(dataFileName)

        byte[] xmlBytes = ingestFile.readBytes()

        FileImportParameters fileImportParameters = new FileImportParameters()

        fileImportParameters.importFile = new FileParameter('nhs_data_dictionary_20261127T113516.json', 'application/xml', xmlBytes)

        MultipartBody importRequest = MultipartBody.builder()
        //  .addPart('folderId', folderId.toString()) // Should now be optional
            .addPart('importFile', 'file.json', MediaType.APPLICATION_XML_TYPE, xmlBytes)
            .build()

        ListResponse<Folder> folders = folderApi.importModel(
            importRequest,
            jsonFolderImporterPlugin.namespace,
            jsonFolderImporterPlugin.name,
            jsonFolderImporterPlugin.version)

        folderLabel = folders.items.get(0).label
        return folders.items.get(0).id
    }

    UUID createBranch(UUID rootId) {
        CreateNewVersionData createNewVersionData = new CreateNewVersionData(
            label: folderLabel,
            branchName: Model.DEFAULT_BRANCH_NAME
        )
        Folder branchFolder = versionedFolderApi.createNewBranchModelVersion(rootId, createNewVersionData)
        return branchFolder.id

    }

}
