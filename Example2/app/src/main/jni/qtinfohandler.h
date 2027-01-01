#ifndef QTINFOHANDLER_H
#define QTINFOHANDLER_H

#include <QObject>
#include <QString>

class QtInfoHandler : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QString timingText READ timingText WRITE setTimingText NOTIFY timingChanged)

public:
    explicit QtInfoHandler(QObject *parent = nullptr);

    QString timingText() const;
    void setTimingText(const QString &text);

public slots:
    void showAboutQt();

signals:
    void timingChanged();

private:
    QString m_timingText;
};

#endif
