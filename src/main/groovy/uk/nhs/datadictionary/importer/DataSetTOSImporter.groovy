package uk.nhs.datadictionary.importer

import com.fasterxml.jackson.annotation.JsonIgnore
import groovy.util.logging.Slf4j
import jakarta.inject.Inject
import jakarta.inject.Provider
import jakarta.inject.Singleton
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.maurodata.domain.datamodel.DataClass
import org.maurodata.domain.datamodel.DataElement
import org.maurodata.domain.datamodel.DataModel
import org.maurodata.domain.datamodel.DataType
import org.maurodata.domain.facet.SemanticLink
import org.maurodata.domain.facet.SemanticLinkType
import org.maurodata.domain.folder.Folder
import org.maurodata.domain.model.AdministeredItem
import org.maurodata.persistence.model.PathRepository
import org.maurodata.plugin.importer.DataModelImporterPlugin
import org.maurodata.plugin.importer.FileImportParameters
import org.maurodata.plugin.importer.FileParameter
import uk.nhs.datadictionary.NhsDataDictionary
import uk.nhs.datadictionary.services.ElementService
import uk.nhs.datadictionary.services.NhsDataDictionaryService

@Singleton
@Slf4j
class DataSetTOSImporter implements DataModelImporterPlugin <FileImportParameters>{

    @Inject
    @JsonIgnore
    PathRepository pathRepository

    @Inject
    @JsonIgnore
    ElementService elementService

    @Inject
    @JsonIgnore
    Provider<NhsDataDictionaryService> nhsDataDictionaryServiceProvider

    @Override
    String getVersion() {
        "1.0.0"
    }

    String displayName = 'NHS Data Dictionary TOS Dataset Importer'

    @Override
    List<DataModel> importDomain(FileImportParameters params) {
        Folder folder = calculateDataDictionaryFolder(params.folderId)
        Set<DataElement> dataElements = elementService.getAll(folder.id, nhsDataDictionaryServiceProvider.get(), true)
        Workbook workbook = WorkbookFactory.create(params.importFile.inputStream)
        DataModel dataModel = new DataModel(label: params.importFile.fileName)
        DataType stringDataType = new DataType(
            label: "String",
            dataModel: dataModel,
            dataTypeKind: DataType.DataTypeKind.PRIMITIVE_TYPE
        )
        dataModel.dataTypes.add(stringDataType)
        try {
            dataModel.label = getDataModelLabel(workbook)
            Map<String, Sheet> dataClassSheets = getDataClassSheets(workbook)
            Integer webOrder = 0
            dataClassSheets.each {name, sheet ->
                DataClass dataClass = getDataClassFromSheet(name, sheet, stringDataType, dataElements)
                dataModel.dataClasses.add(dataClass)
                dataClass.metadata(
                    NhsDataDictionary.METADATA_DATASET_ELEMENT_NAMESPACE,
                    NhsDataDictionary.DATASET_TABLE_KEY_WEB_ORDER,
                    webOrder.toString()
                )
                webOrder++

            }


        } finally {
            workbook.close()
        }
        return [dataModel]

    }

    @Override
    Boolean handlesContentType(String contentType) {
        return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" == contentType
    }

    @Override
    Class<FileImportParameters> importParametersClass() {
        return FileImportParameters
    }

    @JsonIgnore
    static String getDataModelLabel(Workbook workbook) {
        Sheet frontSheet = workbook.getSheet("Data Set Details")
        Cell cell = frontSheet.getRow(1).getCell(1)
        return cell.stringCellValue
    }

    @JsonIgnore
    static Map<String, Sheet> getDataClassSheets(Workbook workbook) {
        Sheet frontSheet = workbook.getSheet("Data Set Details")
        int row = 1
        String cell1Content
        do {
            row++
            cell1Content = frontSheet.getRow(row).getCell(1).stringCellValue
        } while (!cell1Content || !cell1Content.startsWith('Name of Data Group'))

        Map<String, Sheet> dataClassSheets = [:]
        do {
            row++
            cell1Content = frontSheet.getRow(row).getCell(1).stringCellValue
            String cell2Content = frontSheet.getRow(row).getCell(4).stringCellValue
            if(cell1Content && cell2Content) {
                cell1Content = cell1Content.trim()
                cell2Content = cell2Content.trim()
                Sheet dataClassSheet = workbook.getSheet(cell2Content)
                if(dataClassSheet) {
                    dataClassSheets[cell1Content] = dataClassSheet
                }
            }
        } while (cell1Content)

        return dataClassSheets
    }

/**
    static void main(String[] args) {
        DataSetTOSImporter dataSetTOSImporter = new DataSetTOSImporter()
        String[] fileNames = [
            "/Users/james/Downloads/DIDS_TOS_v2.13.xls-1791293014489.xlsx",
            "/Users/james/Downloads/LCSDS_TOS_1.0.9.xlsm"]

        fileNames.each {fileName ->
            File file = new File(fileName)

            FileImportParameters fileImportParameters = new FileImportParameters(
                folderId: UUID.randomUUID(),
                importFile: new FileParameter(
                    fileName: file.name,
                    fileType: "XLSX",
                    fileContents: file.bytes
                )
            )

            List<DataModel> models = dataSetTOSImporter.importDomain(fileImportParameters)

            log.info("Number of models created: ${models.size()}")
        }

    }
**/
    @JsonIgnore
    static DataClass getDataClassFromSheet(String name, Sheet sheet, DataType stringDataType, Set<DataElement> dataElements) {
        DataClass dataClass = new DataClass(label: name)
        int colNum = 0
        int rowNum = 0
        boolean found = false
        while(!found && rowNum < 10) {
            colNum = 0
            Row row = sheet.getRow(rowNum)
            while(!found && colNum < 20) {
                Cell cell = row.getCell(colNum)
                if(cell && cell.stringCellValue && cell.stringCellValue.trim() == "DATA ITEM NAME") {
                    found = true
                }
                colNum++
            }
            rowNum++
        }
        if(!found) {
            log.error("Could not find DATA ITEM NAME in sheet: ${sheet.sheetName}")
            return dataClass
        }
        int statusCellNo = sheet.getRow(rowNum - 1).cellIterator().findIndexOf {
            it.stringCellValue &&
            (it.stringCellValue.trim() == "DATA ITEM STATUS" ||
             it.stringCellValue.trim() == "M/R/O/P")
        }



        colNum--
        String dataElementName

        int lastRowNum = sheet.getLastRowNum()
        Integer webOrder = 0
        do {
            dataElementName = getCellValue(sheet, rowNum, colNum)
            if(dataElementName && !dataElementName.startsWith("Derived DATA ITEM")) {
                DataElement dataElement = new DataElement(
                    label: dataElementName,
                    dataType: stringDataType,
                    dataClass: dataClass,
                )
                String status = getCellValue(sheet, rowNum, statusCellNo)
                if(status) {
                    dataElement.metadata(
                        NhsDataDictionary.METADATA_DATASET_ELEMENT_NAMESPACE,
                        NhsDataDictionary.DATASET_TABLE_KEY_MRO,
                        status
                    )
                }
                dataElement.metadata(
                    NhsDataDictionary.METADATA_DATASET_ELEMENT_NAMESPACE,
                    NhsDataDictionary.DATASET_TABLE_KEY_WEB_ORDER,
                    webOrder.toString()
                )
                DataElement existingDataElement = dataElements.find { it.label == dataElementName }
                if(dataElements.find { it.label == dataElementName }) {
                    dataElement.semanticLinks.add(
                        new SemanticLink(
                            target: existingDataElement,
                            targetMultiFacetAwareItemId: existingDataElement.id,
                            targetMultiFacetAwareItemDomainType: existingDataElement.domainType,
                            linkType: SemanticLinkType.REFINES

                        )
                    )
                }
                dataClass.dataElements.add(dataElement)
                webOrder++

            }
            rowNum++
        } while(rowNum < lastRowNum)


        return dataClass

    }

    @JsonIgnore
    static String getCellValue(Sheet sheet, int rowNum, int colNum) {
        Row row = sheet.getRow(rowNum)
        if(row) {
            Cell cell = row.getCell(colNum)
            if(cell) {
                return cell.stringCellValue
            }
        }
        return null
    }

    Folder calculateDataDictionaryFolder(UUID folderId) {
        // Implementation for retrieving the data dictionary folder
        List<AdministeredItem> parents = pathRepository.readParentItems(new Folder(id: folderId))

        return parents.find {parent ->
            parent instanceof Folder &&
                parent.label == NhsDataDictionary.FOLDER_NAME
        } as Folder
    }



}
