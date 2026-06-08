package com.peerpay.util;

public class Config {
    public String storageFormat = "json"; // json | bin
    public String dataDir = "data";
    public int sampleUsers = 2;

    public String dbUrl;
    public String dbUser;
    public String dbPass;
    public String dbDialect;
    public String dbDdl;
    public boolean dbShowSql;

    public void validate() {
        if (!storageFormat.equals("json") && !storageFormat.equals("bin"))
            throw new IllegalArgumentException("storage.format must be 'json' or 'bin'");
        if (dataDir == null || dataDir.isBlank())
            throw new IllegalArgumentException("data.dir must not be blank");
        if (sampleUsers < 1 || sampleUsers > 1000)
            throw new IllegalArgumentException("sample.users must be 1..1000");

        if (dbUrl == null || dbUrl.isBlank())
            throw new IllegalArgumentException("db.url must not be blank");
        if (dbUser == null || dbUser.isBlank())
            throw new IllegalArgumentException("db.user must not be blank");
    }
}
