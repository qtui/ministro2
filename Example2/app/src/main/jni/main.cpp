#include <QApplication>
#include <QCoreApplication>
#include <QGuiApplication>
#include <QJniObject>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QSysInfo>
#include <QUrl>
#include <QString>

#include "qtinfohandler.h"

int main(int argc, char *argv[])
{
    QApplication app(argc, argv);

    QJniObject activity = QNativeInterface::QAndroidApplication::context();
    QJniObject filesDir = activity.callObjectMethod("getFilesDir", "()Ljava/io/File;");
    QJniObject absPath = filesDir.callObjectMethod("getAbsolutePath", "()Ljava/lang/String;");
    QString qmlImport = absPath.toString() + QStringLiteral("/qml");

    QtInfoHandler qtInfo;
    QQmlApplicationEngine engine;
    engine.rootContext()->setContextProperty("qtInfo", &qtInfo);
    engine.rootContext()->setContextProperty("qtVersion", QString::fromLatin1(qVersion()));
    engine.rootContext()->setContextProperty("qtPlatform", QGuiApplication::platformName());
    engine.rootContext()->setContextProperty("qtArch", QSysInfo::currentCpuArchitecture());
    engine.addImportPath(qmlImport);
    engine.load(QUrl(QStringLiteral("qrc:/main.qml")));
    if (engine.rootObjects().isEmpty())
        return -1;
    return app.exec();
}
