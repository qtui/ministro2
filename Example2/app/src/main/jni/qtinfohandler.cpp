#include "qtinfohandler.h"

#include <QApplication>
#include <QCoreApplication>
#include <QJniObject>

QtInfoHandler::QtInfoHandler(QObject *parent)
    : QObject(parent)
{
}

QString QtInfoHandler::timingText() const
{
    return m_timingText;
}

void QtInfoHandler::setTimingText(const QString &text)
{
    if (m_timingText == text)
        return;
    m_timingText = text;
    emit timingChanged();
}

QString QtInfoHandler::timingDetailText() const
{
    return m_timingDetailText;
}

void QtInfoHandler::setTimingDetailText(const QString &text)
{
    if (m_timingDetailText == text)
        return;
    m_timingDetailText = text;
    emit timingDetailChanged();
}

QString QtInfoHandler::runtimeCheckText() const
{
    return m_runtimeCheckText;
}

void QtInfoHandler::setRuntimeCheckText(const QString &text)
{
    if (m_runtimeCheckText == text)
        return;
    m_runtimeCheckText = text;
    emit runtimeCheckChanged();
}

void QtInfoHandler::showAboutQt()
{
    QApplication::aboutQt();
}

void QtInfoHandler::showProviderInfo()
{
    QJniObject activity = QNativeInterface::QAndroidApplication::context();
    QJniObject provider = QJniObject::fromString(
            QStringLiteral("org.kde.ministro.provider.qt6_7"));
    QJniObject::callStaticMethod<void>(
            "org/kde/ministro/QtProviderInfoActivity",
            "start",
            "(Landroid/content/Context;Ljava/lang/String;)V",
            activity.object(),
            provider.object());
}
