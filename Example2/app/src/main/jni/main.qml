import QtQuick
import QtQuick.Window

Window {
    id: window
    visible: true
    width: 480
    height: 920
    title: "Qt " + qtVersion + " via Ministro Provider"
    color: "#1e3a5f"

    property int clicks: 0

    Column {
        anchors.centerIn: parent
        width: parent.width - 64
        spacing: 18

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

        Text {
            width: parent.width
            color: "#d7e3f4"
            font.pixelSize: 18
            horizontalAlignment: Text.AlignHCenter
            text: "QML clicks: " + window.clicks
        }

        Text {
            width: parent.width
            color: "#b8cfe8"
            font.pixelSize: 13
            horizontalAlignment: Text.AlignHCenter
            wrapMode: Text.WordWrap
            text: qtInfo.timingText
        }

        Text {
            width: parent.width
            color: "#b8cfe8"
            font.pixelSize: 12
            horizontalAlignment: Text.AlignHCenter
            wrapMode: Text.WordWrap
            text: qtInfo.runtimeCheckText
        }
    }

    MouseArea {
        anchors.fill: parent
        z: -1
        onClicked: window.clicks++
    }
}
