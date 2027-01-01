#ifndef QTINFOHANDLER_H
#define QTINFOHANDLER_H

#include <QObject>
#include <QString>

class QtInfoHandler : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QString timingText READ timingText WRITE setTimingText NOTIFY timingChanged)
    Q_PROPERTY(QString runtimeCheckText READ runtimeCheckText WRITE setRuntimeCheckText NOTIFY runtimeCheckChanged)

public:
    explicit QtInfoHandler(QObject *parent = nullptr);

    QString timingText() const;
    void setTimingText(const QString &text);

    QString runtimeCheckText() const;
    void setRuntimeCheckText(const QString &text);

public slots:
    void showAboutQt();

signals:
    void timingChanged();
    void runtimeCheckChanged();

private:
    QString m_timingText;
    QString m_runtimeCheckText;
};

#endif
