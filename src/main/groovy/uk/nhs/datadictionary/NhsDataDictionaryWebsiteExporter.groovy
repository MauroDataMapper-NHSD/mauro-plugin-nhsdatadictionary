package uk.nhs.datadictionary

import com.fasterxml.jackson.annotation.JsonIgnore
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import groovy.xml.XmlParser
import io.micronaut.context.ApplicationContext
import io.micronaut.scheduling.TaskExecutors
import io.micronaut.scheduling.annotation.ExecuteOn
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.maurodata.domain.folder.Folder
import org.maurodata.plugin.exporter.FolderExporterPlugin
import org.maurodata.plugin.exporter.json.JsonFolderExporterPlugin
import org.maurodata.plugin.importer.FolderImporterPlugin
import uk.nhs.datadictionary.publish.website.WebsiteUtility
import uk.nhs.datadictionary.services.NhsDataDictionaryService

@Slf4j
@Singleton
@CompileStatic
class NhsDataDictionaryWebsiteExporter implements FolderExporterPlugin {

    @Inject
    @JsonIgnore
    WebsiteUtility websiteUtility

    @Inject
    @JsonIgnore
    ApplicationContext applicationContext


    @Override
    String getVersion() {
        "1.0.0"
    }

    String displayName = 'NHS Data Dictionary DITA Website Exporter'

    @Override
    @ExecuteOn(TaskExecutors.BLOCKING)
    byte[] exportModel(Folder model) {
        NhsDataDictionaryService nhsDataDictionaryService = applicationContext.getBean(NhsDataDictionaryService)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(model.id)
        nhsDataDictionaryService.setApiProperties(dataDictionary)
        nhsDataDictionaryService.loadBranchInformation(dataDictionary)
        return websiteUtility.generateWebsite(dataDictionary, new DataDictionaryImportParameters())
    }

    @Override
    String getFileExtension() {
        return ".zip"
    }

    @Override
    String getContentType() {
        return "application/zip"
    }

    @Override
    String getFileName(Folder model) {
        return null
    }

    @Override
    @ExecuteOn(TaskExecutors.BLOCKING)
    byte[] exportModels(Collection<Folder> models) {
        return exportModel(models[0])
    }
}
