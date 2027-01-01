#include "qtinfohandler.h"

#include <QApplication>

QtInfoHandler::QtInfoHandler(QObject *parent)
    : QObject(parent)
{
}

void QtInfoHandler::showAboutQt()
{
    QApplication::aboutQt();
}
