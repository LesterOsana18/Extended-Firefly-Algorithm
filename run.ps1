Write-Host "Compiling..."
# Collect all .java files under src/
$sources = Get-ChildItem -Recurse src -Filter *.java | ForEach-Object { $_.FullName }
javac -d bin $sources
if ($LASTEXITCODE -ne 0) {
    Write-Host "Compilation failed."
    exit $LASTEXITCODE
}
Write-Host "Running..."
java -cp bin App
