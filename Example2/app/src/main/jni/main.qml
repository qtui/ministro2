import QtQuick
import QtQuick.Window

Window {
    id: window
    visible: true
    width: 480
    height: 760
    title: "Qt " + qtVersion + " via Ministro Provider"
    color: "#1e3a5f"

    property int clicks: 0

    Flickable {
        id: flick
        anchors.fill: parent
        contentWidth: width
        contentHeight: contentColumn.height + 32
        clip: true
        boundsBehavior: Flickable.StopAtBounds

        MouseArea {
            width: flick.width
            height: contentColumn.height + 32
            z: -1
            onClicked: window.clicks++
        }

        Column {
            id: contentColumn
            x: 16
            y: 16
            width: flick.width - 32
            spacing: 16

            Text {
                width: parent.width
                color: "white"
                font.pixelSize: 32
                font.bold: true
                horizontalAlignment: Text.AlignHCenter
                text: "Qt Quick UI"
            }

            Text {
                width: parent.width
                color: "#d7e3f4"
                font.pixelSize: 20
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.WordWrap
                text: "Qt QML UI running\nfrom Provider shared libs\n\nQt version: " + qtVersion
                    + "\nPlatform: " + qtPlatform
                    + "\nArchitecture: " + qtArch
            }

            Rectangle {
                width: parent.width
                height: 56
                radius: 10
                color: aboutArea.pressed ? "#1565c0" : "#42a5f5"

                Text {
                    anchors.centerIn: parent
                    color: "white"
                    font.pixelSize: 22
                    font.bold: true
                    text: "About Qt"
                }

                MouseArea {
                    id: aboutArea
                    anchors.fill: parent
                    onClicked: qtInfo.showAboutQt()
                }
            }

            Rectangle {
                width: parent.width
                height: 56
                radius: 10
                color: providerArea.pressed ? "#1565c0" : "#42a5f5"

                Text {
                    anchors.centerIn: parent
                    color: "white"
                    font.pixelSize: 20
                    font.bold: true
                    text: "About Ministro / Provider"
                }

                MouseArea {
                    id: providerArea
                    anchors.fill: parent
                    onClicked: qtInfo.showProviderInfo()
                }
            }

            Text {
                width: parent.width
                color: "#d7e3f4"
                font.pixelSize: 18
                horizontalAlignment: Text.AlignHCenter
                text: "QML clicks: " + window.clicks
            }

            Rectangle {
                width: parent.width
                height: 1
                color: "#4a6f95"
            }

            Text {
                width: parent.width
                color: "white"
                font.pixelSize: 20
                font.bold: true
                text: "Load timing summary"
            }

            Text {
                width: parent.width
                color: "#d7e3f4"
                font.family: "monospace"
                font.pixelSize: 16
                horizontalAlignment: Text.AlignLeft
                wrapMode: Text.WordWrap
                text: qtInfo.timingText
            }

            Rectangle {
                width: parent.width
                height: 1
                color: "#4a6f95"
            }

            Text {
                width: parent.width
                color: "white"
                font.pixelSize: 20
                font.bold: true
                text: "Load timing details"
            }

            Text {
                width: parent.width
                color: "#d7e3f4"
                font.family: "monospace"
                font.pixelSize: 15
                horizontalAlignment: Text.AlignLeft
                wrapMode: Text.WordWrap
                text: qtInfo.timingDetailText
            }

            Rectangle {
                width: parent.width
                height: 1
                color: "#4a6f95"
            }

            Text {
                width: parent.width
                color: "#b8cfe8"
                font.family: "monospace"
                font.pixelSize: 14
                horizontalAlignment: Text.AlignLeft
                wrapMode: Text.WordWrap
                text: qtInfo.runtimeCheckText
            }
        }
    }
}
