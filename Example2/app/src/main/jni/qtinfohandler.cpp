#include "qtinfohandler.h"

#include <QApplication>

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

void QtInfoHandler::showAboutQt()
{
    QApplication::aboutQt();
}
