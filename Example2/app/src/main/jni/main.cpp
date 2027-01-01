#include <QApplication>
#include <QCoreApplication>
#include <QElapsedTimer>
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
    QElapsedTimer nativeTimer;
    nativeTimer.start();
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

    QString timingSummary;
    timingSummary += QStringLiteral("  provider prepare: %1 ms\n")
            .arg(qEnvironmentVariable("MINISTRO_TIMING_PREPARE_MS", "0.0"));
    timingSummary += QStringLiteral("  qml extract: %1 ms\n")
            .arg(qEnvironmentVariable("MINISTRO_TIMING_EXTRACT_MS", "0.0"));
    timingSummary += QStringLiteral("  Qt libraries: %1 ms\n")
            .arg(qEnvironmentVariable("MINISTRO_TIMING_LIBS_MS", "0.0"));
    timingSummary += QStringLiteral("  main library: %1 ms\n")
            .arg(qEnvironmentVariable("MINISTRO_TIMING_MAIN_LIB_MS", "0.0"));
    timingSummary += QStringLiteral("  native/QML init: %1 ms").arg(nativeTimer.elapsed());

    QString timingDetail;
    const QString detail = qEnvironmentVariable("MINISTRO_TIMING_LIB_DETAIL");
    for (const QString &item : detail.split(';', Qt::SkipEmptyParts)) {
        QString line = item;
        line.replace('=', QStringLiteral(": "));
        timingDetail += QStringLiteral("  %1 ms\n").arg(line);
    }
    if (timingDetail.isEmpty())
        timingDetail = QStringLiteral("  (no per-library data)");
    qtInfo.setTimingText(timingSummary);
    qtInfo.setTimingDetailText(timingDetail);
    qtInfo.setRuntimeCheckText(qEnvironmentVariable("MINISTRO_RUNTIME_CHECK"));

    return app.exec();
}
