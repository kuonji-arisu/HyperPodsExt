# LSPosed loads this class by name from META-INF/xposed/java_init.list.
-keep class com.kuontech.hyperpodsext.Entry {
    public <init>();
    public void onModuleLoaded(...);
    public void onPackageReady(...);
}
