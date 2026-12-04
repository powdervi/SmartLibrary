// Cấu hình tích hợp Backend (ghi đè bằng -P hoặc gradle.properties):
//   smartlib.remoteAuth=true|false      Auth qua REST (HTTP Basic) hay Chế độ Demo
//   smartlib.remoteStudents=true|false  Module Sinh viên qua REST (cần remoteAuth=true)
//   smartlib.remoteCardSession=true|false  Đầu đọc ảo qua Card Session REST (cần remoteAuth=true)
//   smartlib.remoteCardPin=true|false      VERIFY_PIN + GET_INFO qua REST (M2 v1.0 APPROVED; cần remoteCardSession=true)
//   smartlib.remoteCardIssue=true|false    ISSUE_CARD + reconcile qua REST (M2 v1.0 APPROVED; cần remoteCardSession=true)
//   smartlib.remoteUsers=true|false        Cấp tài khoản STUDENT qua POST /api/v1/users (cần remoteStudents=true)
//   smartlib.remoteCardPinChange=true|false  CHANGE_PIN qua REST (M3-PIN-B1; cần remoteCardPin=true)
//   smartlib.remoteCardUnblock=true|false   UNBLOCK bằng PUK qua REST (M3 FINAL; cần remoteCardPin=true)
//   smartlib.remoteCardProfile=true|false   SET_INFO (sửa hồ sơ trên chip) qua REST (M3 FINAL; cần remoteCardPin=true)
//   smartlib.remoteCardPhoto=true|false     SET_PHOTO/GET_PHOTO qua REST (M3 FINAL; cần remoteCardPin=true)
//   smartlib.debugApiUrl=http://10.0.2.2:8080/   (debug, cleartext chỉ cho host local)
//   smartlib.releaseApiUrl=https://...           (release, bắt buộc HTTPS)
fun prop(name: String, def: String): String = (project.findProperty(name) as String?) ?: def
val remoteAuth = prop("smartlib.remoteAuth", "true").toBoolean()
val remoteStudents = prop("smartlib.remoteStudents", "true").toBoolean()
val remoteCardSession = prop("smartlib.remoteCardSession", "true").toBoolean()
val remoteCardPin = prop("smartlib.remoteCardPin", "true").toBoolean()
val remoteCardIssue = prop("smartlib.remoteCardIssue", "true").toBoolean()
val remoteUsers = prop("smartlib.remoteUsers", "true").toBoolean()
val remoteCardPinChange = prop("smartlib.remoteCardPinChange", "true").toBoolean()
val remoteCardUnblock = prop("smartlib.remoteCardUnblock", "true").toBoolean()
val remoteCardProfile = prop("smartlib.remoteCardProfile", "true").toBoolean()
val remoteCardPhoto = prop("smartlib.remoteCardPhoto", "true").toBoolean()

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.smartlibrary.app"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.smartlibrary.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0-demo"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "REMOTE_AUTH", remoteAuth.toString())
        buildConfigField("boolean", "REMOTE_STUDENTS", remoteStudents.toString())
        buildConfigField("boolean", "REMOTE_CARD_SESSION", remoteCardSession.toString())
        buildConfigField("boolean", "REMOTE_CARD_PIN", remoteCardPin.toString())
        buildConfigField("boolean", "REMOTE_CARD_ISSUE", remoteCardIssue.toString())
        buildConfigField("boolean", "REMOTE_USERS", remoteUsers.toString())
        buildConfigField("boolean", "REMOTE_CARD_PIN_CHANGE", remoteCardPinChange.toString())
        buildConfigField("boolean", "REMOTE_CARD_UNBLOCK", remoteCardUnblock.toString())
        buildConfigField("boolean", "REMOTE_CARD_PROFILE", remoteCardProfile.toString())
        buildConfigField("boolean", "REMOTE_CARD_PHOTO", remoteCardPhoto.toString())
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"" + prop("smartlib.debugApiUrl", "http://10.0.2.2:8080/") + "\"")
        }
        release {
            val releaseUrl = prop("smartlib.releaseApiUrl", "https://smartlibrary.invalid/")
            require(releaseUrl.startsWith("https://")) { "smartlib.releaseApiUrl phải dùng HTTPS" }
            buildConfigField("String", "API_BASE_URL", "\"" + releaseUrl + "\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.recyclerview)
    implementation(libs.glide)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
