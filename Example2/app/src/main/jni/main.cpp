#include <QCoreApplication>
#include <QGuiApplication>
#include <QJniObject>
#include <QQmlApplicationEngine>
#include <QUrl>
#include <QString>

int main(int argc, char *argv[])
{
    QGuiApplication app(argc, argv);

    QJniObject activity = QNativeInterface::QAndroidApplication::context();
    QJniObject filesDir = activity.callObjectMethod("getFilesDir", "()Ljava/io/File;");
    QJniObject absPath = filesDir.callObjectMethod("getAbsolutePath", "()Ljava/lang/String;");
    QString qmlImport = absPath.toString() + QStringLiteral("/qml");

    QQmlApplicationEngine engine;
    engine.addImportPath(qmlImport);
    engine.load(QUrl(QStringLiteral("qrc:/main.qml")));
    if (engine.rootObjects().isEmpty())
        return -1;
    return app.exec();
}
