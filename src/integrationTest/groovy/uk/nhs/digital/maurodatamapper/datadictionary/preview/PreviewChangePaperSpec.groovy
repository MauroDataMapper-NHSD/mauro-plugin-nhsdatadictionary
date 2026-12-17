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
import org.maurodata.plugin.importer.FileImportParameters
import org.maurodata.plugin.importer.FileParameter
import org.maurodata.plugin.importer.json.JsonFolderImporterPlugin
import org.maurodata.web.ListResponse
import spock.lang.Shared
import spock.lang.Specification
import uk.nhs.datadictionary.DataDictionaryImportParameters
import uk.nhs.datadictionary.NhsDDDataSet
import uk.nhs.datadictionary.NhsDDElement
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.NhsDataDictionaryImporter
import uk.nhs.datadictionary.NhsDataDictionaryWebsiteExporter
import uk.nhs.datadictionary.api.NhsDataDictionaryApi
import uk.nhs.datadictionary.publish.DaisyDiffHelper
import uk.nhs.datadictionary.publish.changePaper.ChangePaper
import uk.nhs.datadictionary.publish.changePaper.ChangePaperPdfUtility
import uk.nhs.datadictionary.publish.structure.datasets.DataSetSection
import uk.nhs.datadictionary.publish.structure.datasets.other.OtherDataSetTable
import uk.nhs.datadictionary.services.DataDictionaryComponentService
import uk.nhs.datadictionary.services.NhsDataDictionaryService
import uk.nhs.digital.maurodatamapper.datadictionary.DictionaryIntegrationSpec

import java.nio.file.Files
import java.nio.file.Path

@Slf4j
@MicronautTest(startApplication = true, environments = ['test'])
class PreviewChangePaperSpec  extends DictionaryIntegrationSpec {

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
    FileImportParameters dataDictionaryImportParameters



    void setupSpec() {
        rootId = ingestBranch()
        branchId = createBranch(rootId)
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

    void "Code-set terms are preserved after branch references are remapped"() {
        given:
        String elementName = "ACTIVITY LOCATION TYPE CODE (SEXUAL AND REPRODUCTIVE HEALTH SERVICE)"
        NhsDataDictionary thisDataDictionary = nhsDataDictionaryService.buildDataDictionary(rootId)
        NhsDataDictionary branchDataDictionary = nhsDataDictionaryService.buildDataDictionary(branchId)
        NhsDDElement thisElement = thisDataDictionary.elements[elementName]
        NhsDDElement branchElement = branchDataDictionary.elements[elementName]

        assert thisElement
        assert branchElement

        UUID thisCodeSetId = thisElement.catalogueItem.dataType.modelResourceId
        UUID branchCodeSetId = branchElement.catalogueItem.dataType.modelResourceId
        List<String> thisMappedCodes = (thisDataDictionary.elementCodeSetCodes[thisCodeSetId] ?: [])
            .collect { it.code }
            .sort()
        List<String> branchMappedCodes = (branchDataDictionary.elementCodeSetCodes[branchCodeSetId] ?: [])
            .collect { it.code }
            .sort()
        List<String> thisElementCodes = (thisElement.codes ?: [])
            .findAll { !it.isDefault }
            .collect { it.code }
            .sort()
        List<String> branchElementCodes = (branchElement.codes ?: [])
            .findAll { !it.isDefault }
            .collect { it.code }
            .sort()

        String diagnostic = """Code-set terms differ after resolving each branch's modelResourceId.
Original modelResourceId: ${thisCodeSetId}
Branch modelResourceId: ${branchCodeSetId}
Original lookup key present: ${thisDataDictionary.elementCodeSetCodes.containsKey(thisCodeSetId)}
Branch lookup key present: ${branchDataDictionary.elementCodeSetCodes.containsKey(branchCodeSetId)}
Original mapped codes: ${thisMappedCodes}
Branch mapped codes: ${branchMappedCodes}
Original element codes: ${thisElementCodes}
Branch element codes: ${branchElementCodes}"""

        expect:
        assert thisCodeSetId != branchCodeSetId: diagnostic
        assert thisDataDictionary.elementCodeSetCodes.containsKey(thisCodeSetId): diagnostic
        assert branchDataDictionary.elementCodeSetCodes.containsKey(branchCodeSetId): diagnostic
        assert thisMappedCodes == branchMappedCodes: diagnostic
        assert thisElementCodes == branchElementCodes: diagnostic
    }

    void "Pathology Core data set is unchanged in a new branch"() {
        given:
        String dataSetName = "Cancer Outcomes and Services Data Set - Pathology: Core"
        NhsDataDictionary thisDataDictionary = nhsDataDictionaryService.buildDataDictionary(rootId)
        NhsDataDictionary previousDataDictionary = nhsDataDictionaryService.buildDataDictionary(branchId)
        NhsDDDataSet thisDataSet = thisDataDictionary.dataSets[dataSetName]
        NhsDDDataSet previousDataSet = previousDataDictionary.dataSets[dataSetName]

        assert thisDataSet
        assert previousDataSet

        DataSetSection thisSection = thisDataSet.publishStructure.sections.find {
            it instanceof DataSetSection
        } as DataSetSection
        DataSetSection previousSection = previousDataSet.publishStructure.sections.find {
            it instanceof DataSetSection
        } as DataSetSection

        assert thisSection
        assert previousSection

        when:
        DataSetSection diff = thisSection.produceDiff(previousSection) as DataSetSection

        then:
        assert diff == null: """Unexpected Pathology Core data-set diff.
Current:
${describeTables(thisSection)}
Previous:
${describeTables(previousSection)}"""
    }

    void "Other data set structures are unchanged in a new branch"() {
        given:
        NhsDataDictionary thisDataDictionary = nhsDataDictionaryService.buildDataDictionary(rootId)
        NhsDataDictionary previousDataDictionary = nhsDataDictionaryService.buildDataDictionary(branchId)
        List<String> differences = []

        when:
        List<String> dataSetNames = (
            thisDataDictionary.dataSets.keySet() + previousDataDictionary.dataSets.keySet()
        ).unique().sort()

        dataSetNames.each { String dataSetName ->
            NhsDDDataSet thisDataSet = thisDataDictionary.dataSets[dataSetName]
            NhsDDDataSet previousDataSet = previousDataDictionary.dataSets[dataSetName]

            if (!thisDataSet || !previousDataSet) {
                differences.add("${dataSetName}: missing from one branch")
                return
            }

            DataSetSection thisSection = getOtherDataSetSection(thisDataSet)
            DataSetSection previousSection = getOtherDataSetSection(previousDataSet)

            if (thisSection == null && previousSection == null) {
                return
            }
            if (thisSection == null || previousSection == null) {
                differences.add("${dataSetName}: Other data-set section missing from one branch")
                return
            }

            DataSetSection diff = thisSection.produceDiff(previousSection) as DataSetSection
            if (diff) {
                differences.add(
                    "${dataSetName}\nCurrent:\n${describeTables(thisSection)}\nPrevious:\n${describeTables(previousSection)}")
            }
        }

        then:
        assert differences.empty: differences.join("\n\n")
    }

    private static DataSetSection getOtherDataSetSection(NhsDDDataSet dataSet) {
        dataSet.publishStructure.sections.find { it instanceof DataSetSection } as DataSetSection
    }

    private static String describeTables(DataSetSection section) {
        section.tables.collect { dataSetTable ->
            OtherDataSetTable table = dataSetTable as OtherDataSetTable
            "${table.header.name} [${table.discriminator}]\n" +
                table.groups.collect { group ->
                    "  ${group.discriminator}: " +
                        group.rows.collect { row -> "${row.discriminator} [${row.diffStatus}]" }.join(", ")
                }.join("\n")
        }.join("\n")
    }
/*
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


*/

}
