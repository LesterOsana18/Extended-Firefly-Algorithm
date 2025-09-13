# Run Instructions

## ⚙️ Setup

1. Install VS Code extension:

   - [Extension Pack for Java](https://marketplace.visualstudio.com/items?itemName=vscjava.vscode-java-pack)

2. Verify `.vscode/settings.json`:

   ```json
   {
     "java.project.sourcePaths": ["src"],
     "java.project.outputPath": "bin"
   }
   ```

---

## 🖥️ Running the Project

3 options to run the project:

### 1. Run in VS Code

1. Go to the Main class `src/App.java`
2. press `F5` to run the project

> Note: There should be already a `bin` folder in the project root with the compiled classes, if not, run the `build.ps1` script or the manual compilation.

### 2. Manual

```powershell
javac -d bin src/*.java src/core/*.java src/objectives/*.java && java -cp bin App
```

### 3. Run in PowerShell

```powershell
./run.ps1
```
