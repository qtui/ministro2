import QtQuick
import QtQuick.Window

Window {
    visible: true
    width: 480
    height: 640
    title: "Qt QML via Provider"
    color: "#1e3a5f"

    property int clicks: 0

    Text {
        anchors.centerIn: parent
        width: parent.width - 48
        color: "white"
        font.pixelSize: 26
        horizontalAlignment: Text.AlignHCenter
        wrapMode: Text.WordWrap
        text: "Qt QML UI running\nfrom Provider shared libs\n\nClicks: " + clicks
    }

    MouseArea {
        anchors.fill: parent
        onClicked: clicks++
    }
}
