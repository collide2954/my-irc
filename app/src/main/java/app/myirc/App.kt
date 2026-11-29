package app.myirc

import android.app.Application

class App : Application() {
    lateinit var repo: IrcRepo
        private set

    override fun onCreate() {
        super.onCreate()
        repo = IrcRepo(this)
    }
}
