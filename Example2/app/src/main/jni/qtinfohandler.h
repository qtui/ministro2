#ifndef QTINFOHANDLER_H
#define QTINFOHANDLER_H

#include <QObject>

class QtInfoHandler : public QObject
{
    Q_OBJECT
public:
    explicit QtInfoHandler(QObject *parent = nullptr);

public slots:
    void showAboutQt();
};

#endif
