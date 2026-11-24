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
package uk.nhs.datadictionary.controllers

import ca.uhn.fhir.context.FhirContext
import com.fasterxml.jackson.databind.ObjectMapper
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import io.micronaut.core.annotation.Nullable
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Part
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.http.multipart.CompletedFileUpload
import io.micronaut.http.server.types.files.StreamedFile
import io.micronaut.scheduling.TaskExecutors
import io.micronaut.scheduling.annotation.ExecuteOn
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import jakarta.inject.Inject
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.hl7.fhir.r4.model.Bundle
import org.hl7.fhir.r4.model.CodeSystem
import org.hl7.fhir.r4.model.Enumerations
import org.hl7.fhir.r4.model.ValueSet
import org.hl7.fhir.r4.model.codesystems.PublicationStatus
import org.maurodata.ErrorHandler
import org.maurodata.domain.datamodel.DataElement
import org.maurodata.domain.folder.Folder
import org.maurodata.domain.model.Model
import org.maurodata.domain.security.Role
import org.maurodata.persistence.cache.AdministeredItemCacheableRepository
import org.maurodata.persistence.folder.FolderRepository
import org.maurodata.persistence.service.RepositoryService
import org.maurodata.plugin.exporter.ModelExporterPlugin
import org.maurodata.plugin.importer.FileImportParameters
import org.maurodata.plugin.importer.FileParameter
import org.maurodata.security.AccessControlService
import org.maurodata.service.plugin.PluginService
import org.maurodata.util.exporter.ExporterUtils
import org.maurodata.web.ListResponse
import org.maurodata.web.PaginationParams
import uk.nhs.datadictionary.NhsDDAttribute
import uk.nhs.datadictionary.NhsDDBusinessDefinition
import uk.nhs.datadictionary.NhsDDClass
import uk.nhs.datadictionary.NhsDDDataSet
import uk.nhs.datadictionary.NhsDDDataSetConstraint
import uk.nhs.datadictionary.NhsDDDataSetFolder
import uk.nhs.datadictionary.NhsDDElement
import uk.nhs.datadictionary.NhsDDSupportingInformation
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.NhsDataDictionaryWebsiteExporter
import uk.nhs.datadictionary.api.NhsDataDictionaryApi
import uk.nhs.datadictionary.fhir.FhirService
import uk.nhs.datadictionary.importer.DataSetTOSImporter
import uk.nhs.datadictionary.publish.changePaper.ChangePaperPreview
import uk.nhs.datadictionary.services.AttributeService
import uk.nhs.datadictionary.services.BusinessDefinitionService
import uk.nhs.datadictionary.services.ClassService
import uk.nhs.datadictionary.services.DataSetConstraintService
import uk.nhs.datadictionary.services.DataSetFolderService
import uk.nhs.datadictionary.services.DataSetService
import uk.nhs.datadictionary.services.ElementService
import uk.nhs.datadictionary.services.NhsDataDictionaryService
import uk.nhs.datadictionary.services.SupportingInformationService
import uk.nhs.datadictionary.utils.StereotypedCatalogueItem

import java.sql.DriverManager
import java.text.SimpleDateFormat

@CompileStatic
@Controller()
@Secured(SecurityRule.IS_AUTHENTICATED)
@Slf4j
class NhsDataDictionaryController implements NhsDataDictionaryApi {

    @Inject ObjectMapper objectMapper

    @Inject NhsDataDictionaryService nhsDataDictionaryService

    @Inject NhsDataDictionaryWebsiteExporter nhsDataDictionaryWebsiteExporter

    @Inject FolderRepository folderRepository

    @Inject ElementService elementService
    @Inject AttributeService attributeService
    @Inject ClassService classService
    @Inject BusinessDefinitionService businessDefinitionService
    @Inject SupportingInformationService supportingInformationService
    @Inject DataSetService dataSetService
    @Inject DataSetFolderService dataSetFolderService
    @Inject DataSetConstraintService dataSetConstraintService

    @Inject
    RepositoryService repositoryService

    @Inject
    AccessControlService accessControlService

    @Inject
    DataSetTOSImporter dataSetTOSImporter

    @Inject
    FhirService fhirService

    final FhirContext fhirContext = FhirContext.forR4()

    @Get('/api/nhsdd/branches')
    List<Folder> branches() {
        nhsDataDictionaryService.branches().findAll {folder ->
            accessControlService.canDoRole(Role.READER, folder)
        }
    }

    @Get('/api/nhsdd/{dictionaryId}/previewPath{?path}')
    List<Map<String, String>> previewPath(UUID dictionaryId, @Nullable @QueryValue List<String> path) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.previewPath(dictionaryId, path)
    }


    @Get('/api/nhsdd/{dictionaryId}/allItems{?params}')
    ListResponse<StereotypedCatalogueItem> allItems(UUID dictionaryId, @Nullable @QueryValue List<String> stereotype, @Nullable @QueryValue String prefix, @Nullable @QueryValue PaginationParams params = new PaginationParams()) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.allItems(dictionaryId, stereotype, prefix, params)
    }

    @Get('/api/nhsdd/{dictionaryId}/publish/changePaper')
    HttpResponse<StreamedFile> generateChangePaper(UUID dictionaryId, @Nullable @QueryValue Boolean dataSets) {
        checkAccessRights(dictionaryId)
        Folder folder = folderRepository.findById(dictionaryId)
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd-MM-yyyy")
        String date = simpleDateFormat.format(new Date())
        String changePaperType = dataSets ? "datasets" : "basic"

        String branchName = folder.branchName ?: 'CRXXXX'


        String filename = "change-paper-${branchName}-${changePaperType}-${date}.zip"

        byte[] zipContents = nhsDataDictionaryService.generateChangePaper(dictionaryId, dataSets)
        return HttpResponse.ok(new StreamedFile(new ByteArrayInputStream(zipContents), MediaType.ZIP_TYPE))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=\"${filename}\"")
            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_ZIP)
            .header("Access-Control-Expose-Headers", "Content-Disposition, Content-Length")
    }


    @Get('/api/nhsdd/{dictionaryId}/statistics')
    Map statistics(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.buildDataDictionary(dictionaryId).statistics()
    }

    @Get('/api/nhsdd/{dictionaryId}/integrityChecks')
    List<LinkedHashMap<String, Object>> integrityChecks(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.integrityChecks(dictionaryId).collect {integrityCheck, errors ->
            [
                checkName: integrityCheck.name,
                description: integrityCheck.description,
                errors: errors.collect {error -> [
                    name: error.component.name,
                    stereotype: error.component.stereotype,
                    retired: error.component.retired,
                    key: error.component.key,
                    catalogueItemId: error.component.catalogueItemId.toString(),
                    description: error.component.description,
                    details: error.details
                ]}
            ]
        }
    }

    @Get('api/nhsdd/{dictionaryId}/preview/changePaper')
    ChangePaperPreview previewChangePaper(UUID dictionaryId, @Nullable @QueryValue Boolean includeDataSets) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.previewChangePaper(dictionaryId, includeDataSets)

    }


    @Get('api/nhsdd/{dictionaryId}/preview/elements')
    List<StereotypedCatalogueItem> indexElements(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        elementService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/elements/{elementId}')
    NhsDDElement showElement(UUID dictionaryId, UUID elementId) {
        checkAccessRights(dictionaryId)
        elementService.show(dictionaryId, elementId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/elements/{elementId}/whereUsed')
    List<Map<String, Object>> elementWhereUsed(UUID dictionaryId, UUID elementId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        elementService.getWhereUsed(dataDictionary, elementId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/attributes')
    List<StereotypedCatalogueItem> indexAttributes(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        attributeService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/attributes/{attributeId}')
    NhsDDAttribute showAttribute(UUID dictionaryId, UUID attributeId) {
        checkAccessRights(dictionaryId)
        attributeService.show(dictionaryId, attributeId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/attributes/{attributeId}/whereUsed')
    List<Map<String, Object>> attributeWhereUsed(UUID dictionaryId, UUID attributeId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        attributeService.getWhereUsed(dataDictionary, attributeId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/classes')
    List<StereotypedCatalogueItem> indexClasses(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        classService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/classes/{classId}')
    NhsDDClass showClass(UUID dictionaryId, UUID classId) {
        checkAccessRights(dictionaryId)
        classService.show(dictionaryId, classId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/classes/{classId}/whereUsed')
    List<Map<String, Object>> classWhereUsed(UUID dictionaryId, UUID classId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        classService.getWhereUsed(dataDictionary, classId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/businessDefinitions')
    List<StereotypedCatalogueItem> indexBusinessDefinitions(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        businessDefinitionService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/businessDefinitions/{businessDefinitionId}')
    NhsDDBusinessDefinition showBusinessDefinition(UUID dictionaryId, UUID businessDefinitionId) {
        checkAccessRights(dictionaryId)
        businessDefinitionService.show(dictionaryId, businessDefinitionId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/businessDefinitions/{businessDefinitionId}/whereUsed')
    List<Map<String, Object>> businessDefinitionWhereUsed(UUID dictionaryId, UUID businessDefinitionId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        businessDefinitionService.getWhereUsed(dataDictionary, businessDefinitionId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/supportingInformation')
    List<StereotypedCatalogueItem> indexSupportingInformation(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        supportingInformationService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/supportingInformation/{supportingInformationId}')
    NhsDDSupportingInformation showSupportingInformation(UUID dictionaryId, UUID supportingInformationId) {
        checkAccessRights(dictionaryId)
        supportingInformationService.show(dictionaryId, supportingInformationId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/supportingInformation/{supportingInformationId}/whereUsed')
    List<Map<String, Object>> supportingInformationWhereUsed(UUID dictionaryId, UUID supportingInformationId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        supportingInformationService.getWhereUsed(dataDictionary, supportingInformationId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/dataSetConstraints')
    List<StereotypedCatalogueItem> indexDataSetConstraints(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        dataSetConstraintService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetConstraints/{dataSetConstraintId}')
    NhsDDDataSetConstraint showDataSetConstraint(UUID dictionaryId, UUID dataSetConstraintId) {
        checkAccessRights(dictionaryId)
        dataSetConstraintService.show(dictionaryId, dataSetConstraintId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetConstraints/{dataSetConstraintId}/whereUsed')
    List<Map<String, Object>> dataSetConstraintWhereUsed(UUID dictionaryId, UUID dataSetConstraintId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        dataSetConstraintService.getWhereUsed(dataDictionary, dataSetConstraintId)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSets')
    List<StereotypedCatalogueItem> indexDataSets(UUID dictionaryId, @Nullable @QueryValue Boolean includeDeleted) {
        checkAccessRights(dictionaryId)
        dataSetService.index(dictionaryId, nhsDataDictionaryService, includeDeleted)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSets/{dataSetId}')
    NhsDDDataSet showDataSet(UUID dictionaryId, UUID dataSetId) {
        checkAccessRights(dictionaryId)
        dataSetService.show(dictionaryId, dataSetId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSets/{dataSetId}/whereUsed')
    List<Map<String, Object>> dataSetWhereUsed(UUID dictionaryId, UUID dataSetId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        dataSetService.getWhereUsed(dataDictionary, dataSetId)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/root')
    NhsDDDataSetFolder indexDataSetFolders(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        dataSetFolderService.show(dictionaryId, null, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/{dataSetFolderId}')
    NhsDDDataSetFolder indexDataSetFolders(UUID dictionaryId, UUID dataSetFolderId) {
        checkAccessRights(dictionaryId)
        dataSetFolderService.show(dictionaryId, dataSetFolderId, nhsDataDictionaryService)
    }

    @Get('api/nhsdd/{dictionaryId}/preview/dataSetFolders/{dataSetFolderId}/whereUsed')
    List<Map<String, Object>> dataSetFolderWhereUsed(UUID dictionaryId, UUID dataSetFolderId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)
        dataSetFolderService.getWhereUsed(dataDictionary, dataSetFolderId)
    }


    @Get('api/nhsdd/{dictionaryId}/preview/allItemsIndex')
    List<StereotypedCatalogueItem> allItemsIndex(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        nhsDataDictionaryService.allItemsIndex(dictionaryId)
    }

    @Get('api/admin/status')
    Map status() {
        accessControlService.checkAuthenticated()
        List<Map<String, Serializable>> databaseDrivers = DriverManager.getDrivers().asIterator().collect { driver ->
                return [
                    "class"  : driver.getClass().canonicalName,
                    "version": "${driver.majorVersion}.${driver.minorVersion}",
                ] as Map<String, Serializable>
            }

        return [
            'Mauro Data Mapper Version'       : '0.0.3-SNAPSHOT',
            'Java Version'                    : System.getProperty('java.version'),
            'Java Vendor'                     : System.getProperty('java.vendor'),
            'OS Name'                         : System.getProperty('os.name'),
            'OS Version'                      : System.getProperty('os.version'),
            'OS Architecture'                 : System.getProperty('os.arch'),
            'Driver Manager Drivers Available': databaseDrivers
        ]
    }

    @Get('/api/nhsdd/{dictionaryId}/publish/website')
    @ExecuteOn(TaskExecutors.BLOCKING)
    HttpResponse<StreamedFile> generateWebsite(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        Folder folder = folderRepository.loadWithContent(dictionaryId)
        folder.setAssociations()
        byte[] byteResponse = nhsDataDictionaryWebsiteExporter.exportModel(folder)

        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd-MM-yyyy")
        String date = simpleDateFormat.format(new Date())

        String branchName = folder.branchName?:folder.modelVersionTag?:folder.modelVersion

        String filename = "website-${branchName}-${date}.zip"

        return HttpResponse.ok(new StreamedFile(new ByteArrayInputStream(byteResponse), MediaType.ZIP_TYPE))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=\"${filename}\"")
            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_ZIP)
            .header("Access-Control-Expose-Headers", "Content-Disposition, Content-Length")
    }

    void checkAccessRights(UUID branchId) {
        Folder folder = folderRepository.findById(branchId)
        ErrorHandler.handleErrorOnNullObject(HttpStatus.NOT_FOUND, folder, "Item with id ${branchId} not found")
        accessControlService.checkRole(Role.READER, folder)
    }

    @Get('/api/nhsdd/{dictionaryId}/applyEdits')
    HttpResponse<Boolean> applyEdits(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary dataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)

        dataDictionary.allComponents.each {
            if(it.catalogueItem.description && it.catalogueItem.description.contains('<a href="https://datadictionary.nhs.uk/data_sets/supporting_data_sets/overviews/hodf_data_set_overview/healthcare_operational_data_flows__acute__data_set_introduction.html">')) {
                System.err.println("${it.stereotype} - ${it.name}")
                it.catalogueItem.description =
                    it.catalogueItem.description.replace('<a href="https://datadictionary.nhs.uk/data_sets/supporting_data_sets/overviews/hodf_data_set_overview/healthcare_operational_data_flows__acute__data_set_introduction.html">',
                                                         '<a href="fo:Data Sets|fo:Supporting Data Sets|fo:HODF Data Set">')
                    repositoryService.getAdministeredItemRepository(it.catalogueItem.domainType).update(it.catalogueItem)
            }
        }
        return HttpResponse.ok(Boolean.TRUE)
    }


    @Post(
        uri = "api/nhsdd/{dictionaryId}/preview/dataSets/",
        consumes = MediaType.MULTIPART_FORM_DATA
    )
    NhsDDDataSet upload(UUID dictionaryId, UUID folderId, @Part("file") CompletedFileUpload file) {
        checkAccessRights(dictionaryId)
        dataSetTOSImporter.importDomain(
            new FileImportParameters(
                importFile: new FileParameter(
                    file.name,
                    file.contentType.toString(),
                    file.inputStream
                )
            )
        )
        return null
    }


    AdministeredItemCacheableRepository getAdministeredItemRepository(String domainType) {
        AdministeredItemCacheableRepository administeredItemRepository = repositoryService.getAdministeredItemRepository(domainType)
        if (!administeredItemRepository) throw new HttpStatusException(HttpStatus.NOT_FOUND, "Domain type [$domainType] not found")
        administeredItemRepository
    }


    @Get('/api/nhsdd/{dictionaryId}/publish/codeSystems')
    @ExecuteOn(TaskExecutors.BLOCKING)
    HttpResponse<String> generateCodeSystems(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary nhsDataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)

        Set<NhsDDAttribute> attributes = nhsDataDictionary.getAttributes().values() as Set<NhsDDAttribute>

        Bundle bundle = new Bundle()
        bundle.setType(Bundle.BundleType.COLLECTION)
        Date date = new Date()
        attributes
            .findAll {it.codes.size() > 0}
            .sort {it.name}
            .each {attribute ->
                bundle.addEntry().setResource(fhirService.codeSystemFromAttribute(attribute, date))
            }

        return HttpResponse.ok(
            fhirContext.newJsonParser()
                .setPrettyPrint(true)
                .encodeResourceToString(bundle)
        ).contentType(
            MediaType.of("application/fhir+json")
        )
    }

    @Get('/api/nhsdd/{dictionaryId}/publish/valueSets')
    @ExecuteOn(TaskExecutors.BLOCKING)
    HttpResponse<String> generateValueSets(UUID dictionaryId) {
        checkAccessRights(dictionaryId)
        NhsDataDictionary nhsDataDictionary = nhsDataDictionaryService.buildDataDictionary(dictionaryId)

        Set<NhsDDElement> elements = nhsDataDictionary.getElements().values() as Set<NhsDDElement>

        Bundle bundle = new Bundle()
        bundle.setType(Bundle.BundleType.SEARCHSET)
        Date date = new Date()
        elements
            .findAll {it.codes.size() > 0}
            .sort {it.name}
            .each {element ->

                bundle.addEntry().setResource(fhirService.valueSetFromElement(element, date))
            }


        return HttpResponse.ok(
            fhirContext.newJsonParser()
                .setPrettyPrint(true)
                .encodeResourceToString(bundle)
        ).contentType(
            MediaType.of("application/fhir+json")
        )
    }


        /*
            @Transactional
            def newVersion() {
                log.debug("Creating a new version...")
                CatalogueUser currentUser = getCurrentUser()
                long startTime = System.currentTimeMillis()
                UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
                UUID newVersionedFolderId = nhsDataDictionaryService.newVersion(currentUser, versionedFolderId)
                log.debug(Utils.timeTaken(startTime))
                respond([newVersionedFolderId.toString()])
            }
        */
/*
    def previewChangePaper() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        boolean includeDataSets = params.boolean('includeDataSets') ?: false
        respond nhsDataDictionaryService.previewChangePaper(versionedFolderId, includeDataSets)
    }



    def integrityChecks() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        respond integrityChecks: nhsDataDictionaryService.integrityChecks(versionedFolderId)
    }

    def allItemsIndex() {
        respond nhsDataDictionaryService.allItemsIndex(UUID.fromString(params.versionedFolderId))
    }


    // Publication endpoints - generate documents



    def generateChangePaper() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        File file = nhsDataDictionaryService.generateChangePaper(versionedFolderId,
                                                                 params.boolean('dataSets')?: false,
                                                                 params.boolean('test')?: false)

        header 'Access-Control-Expose-Headers', 'Content-Disposition'
        render(file: file, fileName: file.name, contentType: "application/zip")
    }

    def codeSystemValidateBundle() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        respond nhsDataDictionaryService.codeSystemValidationBundle(versionedFolderId)
    }

    def valueSetValidateBundle() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        respond nhsDataDictionaryService.valueSetValidationBundle(versionedFolderId)
    }

    def shortDescriptions() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        respond nhsDataDictionaryService.shortDescriptions(versionedFolderId)
    }


    def diff() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        respond(nhsDataDictionaryService.diff(versionedFolderId))

    }

    def iso11179() {
        UUID versionedFolderId = UUID.fromString(params.versionedFolderId)
        String response = nhsDataDictionaryService.iso11179(versionedFolderId)
        render (text: response, contentType: "text/xml", encoding: "UTF-8")
    }
*/

}