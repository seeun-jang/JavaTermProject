param(
    [switch]$Offline,
    [switch]$OracleRead,
    [switch]$OracleCrud,
    [switch]$ManagementCrud,
    [switch]$UseIntelliJEnvironment,
    [Nullable[long]]$TopicId
)

$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$savedJavaHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Process')
$savedDbEnvironment = @{}

try {
    $jdkRoot = $savedJavaHome
    if ([string]::IsNullOrWhiteSpace($jdkRoot)) {
        $compiler = Get-Command javac.exe -ErrorAction SilentlyContinue
        if ($compiler) {
            $jdkRoot = Split-Path -Parent (Split-Path -Parent $compiler.Source)
        } else {
            $jdkCandidates = @(Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
                Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } |
                Sort-Object LastWriteTime -Descending)
            if ($jdkCandidates.Count -eq 0) { throw 'JDK 17 or newer is required. Set JAVA_HOME first.' }
            $jdkRoot = $jdkCandidates[0].FullName
        }
    }
    $javaPath = Join-Path $jdkRoot 'bin\java.exe'
    if (-not (Test-Path -LiteralPath $javaPath)) { throw 'JAVA_HOME does not point to a usable JDK.' }
    $env:JAVA_HOME = $jdkRoot

    $maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($maven) {
        $mavenPath = $maven.Source
    } else {
        $ideaRoot = Join-Path $env:ProgramFiles 'JetBrains'
        $mavenCandidates = @(Get-ChildItem -LiteralPath $ideaRoot -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -like 'IntelliJ IDEA*' } |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName 'plugins\maven\lib\maven3\bin\mvn.cmd' } |
            Where-Object { Test-Path -LiteralPath $_ })
        if ($mavenCandidates.Count -eq 0) { throw 'Maven was not found. Install Maven or use IntelliJ Maven verify.' }
        $mavenPath = $mavenCandidates[0]
    }

    $mavenArguments = @('--batch-mode', '--no-transfer-progress', '-f', (Join-Path $projectRoot 'pom.xml'))
    if ($Offline) { $mavenArguments += '--offline' }
    $mavenArguments += 'verify'
    & $mavenPath @mavenArguments
    if ($LASTEXITCODE -ne 0) { throw 'Maven verify failed.' }

    $classpath = (Join-Path $projectRoot 'target\classes') + ';' + (Join-Path $projectRoot 'target\test-classes')
    & $javaPath '-Djava.awt.headless=true' -cp $classpath com.loopai.verification.RepositoryChecks
    if ($LASTEXITCODE -ne 0) { throw 'Repository checks failed.' }
    & $javaPath '-Djava.awt.headless=true' -cp $classpath com.loopai.verification.SwingChecks (Join-Path $projectRoot 'target\ui-preview.png')
    if ($LASTEXITCODE -ne 0) { throw 'Swing checks failed.' }
    & $javaPath '-Djava.awt.headless=true' -cp $classpath com.loopai.verification.ManagementChecks
    if ($LASTEXITCODE -ne 0) { throw 'Member/session repository checks failed.' }
    & $javaPath '-Djava.awt.headless=true' -cp $classpath com.loopai.verification.ManagementSwingChecks (Join-Path $projectRoot 'target')
    if ($LASTEXITCODE -ne 0) { throw 'Member/session Swing checks failed.' }

    if ($OracleRead -or $OracleCrud -or $ManagementCrud) {
        if ($UseIntelliJEnvironment) {
            $configPath = Join-Path $projectRoot '.idea\workspace.xml'
            if (-not (Test-Path -LiteralPath $configPath)) { throw 'IntelliJ workspace.xml was not found.' }
            [xml]$configuration = [IO.File]::ReadAllText($configPath)
            $names = @('LOOP_DB_URL', 'LOOP_DB_USER', 'LOOP_DB_PASSWORD')
            $dbRunConfigurations = @($configuration.SelectNodes('//configuration') | Where-Object {
                @($_.SelectNodes('.//env') | Where-Object { $_.name -in $names }).Count -eq 3
            })
            if ($dbRunConfigurations.Count -ne 1) { throw 'Choose one IntelliJ run configuration containing all three LOOP_DB variables.' }
            foreach ($node in $dbRunConfigurations[0].SelectNodes('.//env')) {
                if ($node.name -in $names) {
                    $savedDbEnvironment[$node.name] = [Environment]::GetEnvironmentVariable($node.name, 'Process')
                    [Environment]::SetEnvironmentVariable($node.name, $node.value, 'Process')
                }
            }
        }
        foreach ($name in @('LOOP_DB_URL', 'LOOP_DB_USER', 'LOOP_DB_PASSWORD')) {
            if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
                throw ('Missing environment variable: ' + $name + '. No values were printed.')
            }
        }
        [xml]$pom = [IO.File]::ReadAllText((Join-Path $projectRoot 'pom.xml'))
        $ns = [Xml.XmlNamespaceManager]::new($pom.NameTable)
        $ns.AddNamespace('m', 'http://maven.apache.org/POM/4.0.0')
        $driver = $pom.SelectSingleNode('/m:project/m:dependencies/m:dependency[m:artifactId="ojdbc11"]', $ns)
        if (-not $driver) { throw 'The existing Oracle JDBC dependency was not found in pom.xml.' }
        $version = $driver.version
        $driverPath = Join-Path $env:USERPROFILE ".m2\repository\com\oracle\database\jdbc\ojdbc11\$version\ojdbc11-$version.jar"
        if (-not (Test-Path -LiteralPath $driverPath)) { throw 'Oracle JDBC jar was not found in the default local Maven repository.' }
        $checker = if ($ManagementCrud) { 'com.loopai.verification.ManagementOracleCheck' } else { 'com.loopai.verification.OracleCrudCheck' }
        $oracleArguments = @('-cp', ($classpath + ';' + $driverPath), $checker)
        if ($OracleCrud -or $ManagementCrud) { $oracleArguments += '--crud' }
        if ($null -ne $TopicId) { $oracleArguments += @('--id', $TopicId.ToString()) }
        & $javaPath @oracleArguments
        if ($LASTEXITCODE -ne 0) { throw 'Oracle verification did not complete. Review the safe error code above.' }
    }
} finally {
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $savedJavaHome, 'Process')
    foreach ($name in $savedDbEnvironment.Keys) {
        [Environment]::SetEnvironmentVariable($name, $savedDbEnvironment[$name], 'Process')
    }
}
