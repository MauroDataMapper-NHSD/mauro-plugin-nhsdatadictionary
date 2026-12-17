package uk.nhs.digital.maurodatamapper.datadictionary.publish.structure

import org.maurodata.domain.datamodel.DataClass
import spock.lang.Specification
import uk.nhs.datadictionary.NhsDDDataSetClass
import uk.nhs.datadictionary.NhsDDDataSetElement
import uk.nhs.datadictionary.publish.changePaper.ChangeFunctions
import uk.nhs.datadictionary.publish.structure.DiffStatus
import uk.nhs.datadictionary.publish.structure.datasets.other.OtherDataSetTable

class OtherDataSetTableIdentitySpec extends Specification {
    void "duplicate display names retain distinct table identities across ordering changes"() {
        given:
        List<OtherDataSetTable> previousTables = [
            buildTable("PATHOLOGY DETAILS 1", "ORGANISATION SITE IDENTIFIER"),
            buildTable("PATHOLOGY DETAILS 2", "CANCER SPECIMEN NATURE")
        ]
        List<OtherDataSetTable> currentTables = [
            buildTable("PATHOLOGY DETAILS 2", "CANCER SPECIMEN NATURE"),
            buildTable("PATHOLOGY DETAILS 1", "ORGANISATION SITE IDENTIFIER")
        ]

        when:
        List<OtherDataSetTable> diffTables = ChangeFunctions.buildDifferencesList(
            currentTables,
            previousTables,
            { OtherDataSetTable currentTable, OtherDataSetTable previousTable ->
                currentTable.produceDiff(previousTable)
            })

        then:
        previousTables[0].header.name == previousTables[1].header.name
        previousTables[0].discriminator != previousTables[1].discriminator
        diffTables.every { it.hierarchicalDiffStatus == DiffStatus.NONE }
    }

    void "duplicate table names retain nested group identities across ordering changes"() {
        given:
        String firstTableLabel = "PATHOLOGY DETAILS PART 1 CONTINUED - CORE - PATHOLOGY 1"
        String secondTableLabel = "PATHOLOGY DETAILS PART 1 CONTINUED - CORE - PATHOLOGY"
        List<OtherDataSetTable> previousTables = [
            buildTableWithGroups(firstTableLabel, [
                ["CANCER SPECIMEN NATURE"]
            ]),
            buildTableWithGroups(secondTableLabel, [
                [
                    "ORGANISATION SITE IDENTIFIER (OF PATHOLOGY TEST REQUEST)",
                    "SAMPLE COLLECTION DATE",
                    "SAMPLE RECEIPT DATE",
                    "ORGANISATION IDENTIFIER (OF AUTHORISING PATHOLOGIST)"
                ]
            ])
        ]
        List<OtherDataSetTable> currentTables = previousTables.reverse()

        when:
        List<OtherDataSetTable> diffTables = ChangeFunctions.buildDifferencesList(
            currentTables,
            previousTables,
            { OtherDataSetTable currentTable, OtherDataSetTable previousTable ->
                currentTable.produceDiff(previousTable)
            })

        then:
        previousTables*.header*.name.toSet().size() == 1
        previousTables*.discriminator.toSet().size() == 2
        diffTables.every { it.hierarchicalDiffStatus == DiffStatus.NONE }
    }

    void "nested group identity stays stable when its rows change"() {
        given:
        OtherDataSetTable previousTable = buildTableWithGroups(
            "PATHOLOGY DETAILS PART 1 CONTINUED - CORE - PATHOLOGY",
            [[
                "ORGANISATION SITE IDENTIFIER (OF PATHOLOGY TEST REQUEST)",
                "SAMPLE COLLECTION DATE",
                "SAMPLE RECEIPT DATE",
                "ORGANISATION IDENTIFIER (OF AUTHORISING PATHOLOGIST)"
            ]])
        OtherDataSetTable currentTable = buildTableWithGroups(
            "PATHOLOGY DETAILS PART 1 CONTINUED - CORE - PATHOLOGY",
            [["CANCER SPECIMEN NATURE"]])

        when:
        OtherDataSetTable diffTable = currentTable.produceDiff(previousTable)

        then:
        diffTable.hierarchicalDiffStatus == DiffStatus.MODIFIED
        diffTable.groups.size() == 1
        diffTable.groups[0].diffStatus == DiffStatus.NONE
        diffTable.groups[0].rows*.diffStatus.toSet() == ([DiffStatus.NEW, DiffStatus.REMOVED] as Set)
    }

    void "headerless group identity stays stable when its rows change"() {
        given:
        OtherDataSetTable previousTable = buildTable("PATHOLOGY DETAILS 1", "ORGANISATION SITE IDENTIFIER")
        OtherDataSetTable currentTable = buildTable("PATHOLOGY DETAILS 1", "CANCER SPECIMEN NATURE")

        when:
        OtherDataSetTable diffTable = currentTable.produceDiff(previousTable)

        then:
        diffTable.hierarchicalDiffStatus == DiffStatus.MODIFIED
        diffTable.groups.size() == 1
        diffTable.groups[0].diffStatus == DiffStatus.NONE
        diffTable.groups[0].rows*.diffStatus.toSet() == ([DiffStatus.NEW, DiffStatus.REMOVED] as Set)
    }

    private static OtherDataSetTable buildTable(String classLabel, String elementName) {
        NhsDDDataSetClass dataSetClass = new NhsDDDataSetClass(
            new DataClass(label: classLabel, description: "Pathology details"))
        dataSetClass.dataSetElements.add(new NhsDDDataSetElement(
            name: elementName,
            mandation: "M",
            webOrder: 0))

        dataSetClass.buildOtherDataSetTable()
    }

    private static OtherDataSetTable buildTableWithGroups(String tableLabel, List<List<String>> groups) {
        DataClass tableDataClass = new DataClass(label: tableLabel, description: "Pathology details")
        NhsDDDataSetClass tableClass = new NhsDDDataSetClass(tableDataClass)

        groups.eachWithIndex { List<String> elementNames, int groupIndex ->
            DataClass groupDataClass = new DataClass(
                label: "Pathology group ${groupIndex + 1}",
                parentDataClass: tableDataClass)
            NhsDDDataSetClass groupClass = new NhsDDDataSetClass(groupDataClass)
            elementNames.eachWithIndex { String elementName, int elementIndex ->
                groupClass.dataSetElements.add(new NhsDDDataSetElement(
                    name: elementName,
                    mandation: "M",
                    webOrder: elementIndex))
            }
            tableClass.dataSetClasses.add(groupClass)
        }

        tableClass.buildOtherDataSetTable()
    }
}
