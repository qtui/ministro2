#include <jni.h>
#include <QtCore/qglobal.h>

extern "C" JNIEXPORT jstring JNICALL
Java_org_kde_ministro_example_MainActivity_nativeQtVersion(JNIEnv *env, jobject)
{
    return env->NewStringUTF(qVersion());
}
