// Pipeline de la pràctica Quality Engineering i Continuous Testing (Windows).
// Aquest fitxer viu a l'arrel del repositori del backend.
// El frontend es descarrega a la carpeta "frontend" durant l'execució.

pipeline {
    agent any

    options {
        timestamps()
        timeout(time: 40, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '10'))
    }

    triggers {
        githubPush()
    }

    parameters {
        booleanParam(name: 'QUALITY_GATE_BLOCKING', defaultValue: true,
            description: 'Si és true, un Quality Gate en estat Failed atura el pipeline. Deixar sempre actiu per a l\'entrega.')
    }

    environment {
        SONAR_HOST_URL = 'http://localhost:9000'
        BACKEND_URL    = 'http://localhost:9966/petclinic'
        FRONTEND_URL   = 'http://localhost:4200'
        FRONTEND_REPO  = 'https://github.com/AbrilVilaltaEscabias/spring-petclinic-angular-Quality-Engineering-.git'
        FRONTEND_BRANCH = 'master'
        NG_CLI_ANALYTICS = 'false'
        // Només s'espera el veredicte del Quality Gate si és bloquejant
        GATE_WAIT      = "${params.QUALITY_GATE_BLOCKING}"
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm
                dir('frontend') {
                    git url: env.FRONTEND_REPO, branch: env.FRONTEND_BRANCH
                }
            }
        }

        stage('Backend: build i tests unitaris') {
            steps {
                // clean verify compila, executa els tests i genera l'informe de JaCoCo
                bat 'mvnw.cmd -B clean verify'
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
                }
            }
        }

        stage('Frontend: tests i cobertura') {
            steps {
                dir('frontend') {
                    bat 'npm ci'
                    bat 'npx ng test --watch=false --code-coverage --browsers=ChromeHeadlessCI'
                }
            }
        }

        stage('SonarQube: backend') {
            steps {
                withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
                    bat 'mvnw.cmd -B org.sonarsource.scanner.maven:sonar-maven-plugin:sonar "-Dsonar.projectKey=petclinic-backend" "-Dsonar.host.url=%SONAR_HOST_URL%" "-Dsonar.qualitygate.wait=%GATE_WAIT%"'
                }
            }
        }

        stage('SonarQube: frontend') {
            steps {
                dir('frontend') {
                    withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
                        bat 'npx @sonar/scan "-Dsonar.host.url=%SONAR_HOST_URL%" "-Dsonar.qualitygate.wait=%GATE_WAIT%"'
                    }
                }
            }
        }

        // Si algun Quality Gate falla, el pipeline s'atura abans d'arribar aquí.

        stage('Backend: arrencada i health check') {
            steps {
                powershell '''
                    $jar = Get-ChildItem target\\*.jar | Where-Object { $_.Name -notlike '*original*' } | Select-Object -First 1
                    # Win32_Process crea el procés totalment desvinculat del pas de Jenkins
                    $cmd = 'cmd /c java -jar "' + $jar.FullName + '" > backend.log 2> backend.err.log'
                    $proc = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $cmd; CurrentDirectory = $PWD.Path }
                    $proc.ProcessId | Out-File -Encoding ascii backend.pid

                    # health check amb reintents (sense sleep fix)
                    $ok = $false
                    for ($i = 1; $i -le 40; $i++) {
                        try {
                            $r = Invoke-WebRequest -UseBasicParsing "$env:BACKEND_URL/actuator/health" -TimeoutSec 3
                            if ($r.StatusCode -eq 200) { $ok = $true; break }
                        } catch { }
                        Start-Sleep -Seconds 3
                    }
                    if (-not $ok) { Get-Content backend.err.log -Tail 30; exit 1 }
                    Write-Host 'Backend operatiu'
                    exit 0
                '''
            }
        }

        stage('API tests: Newman') {
            // Sense "when": si falta la col·lecció, l'etapa ha de FALLAR (no saltar-se en silenci)
            steps {
                // Newman i el reporter s'instal·len localment (postman/package.json),
                // així no depenem de cap instal·lació global ni del PATH del servei de Jenkins
                dir('postman') {
                    bat 'npm ci'
                    bat 'npx newman run PetClinic.postman_collection.json -e Jenkins.postman_environment.json -r cli,htmlextra --reporter-htmlextra-export ..\\newman-report\\report.html'
                }
            }
        }

        stage('Frontend: arrencada') {
            steps {
                powershell '''
                    $frontendDir = Join-Path $PWD.Path 'frontend'
                    # Win32_Process crea el procés totalment desvinculat del pas de Jenkins
                    $cmd = 'cmd /c npx ng serve --port 4200 > ..\\frontend.log 2> ..\\frontend.err.log'
                    $proc = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $cmd; CurrentDirectory = $frontendDir }
                    $proc.ProcessId | Out-File -Encoding ascii frontend.pid

                    $ok = $false
                    for ($i = 1; $i -le 60; $i++) {
                        try {
                            $r = Invoke-WebRequest -UseBasicParsing $env:FRONTEND_URL -TimeoutSec 3
                            if ($r.StatusCode -eq 200) { $ok = $true; break }
                        } catch { }
                        Start-Sleep -Seconds 3
                    }
                    if (-not $ok) {
                        if (Test-Path frontend.err.log) { Get-Content frontend.err.log -Tail 30 }
                        if (Test-Path frontend.log) { Get-Content frontend.log -Tail 30 }
                        exit 1
                    }
                    Write-Host 'Frontend operatiu'
                    exit 0
                '''
            }
        }

        stage('E2E: Playwright') {
            // Sense "when": si falta la suite de Playwright, l'etapa ha de FALLAR
            steps {
                dir('playwright') {
                    bat 'npm ci'
                    bat 'npx playwright install chromium'
                    bat 'npx playwright test'
                }
            }
        }

        stage('Impact analysis: AI (headless)') {
            steps {
                dir('ai-analysis') {
                    bat 'npm ci'
                }
                withCredentials([string(credentialsId: 'copilot-github-token', variable: 'COPILOT_GITHUB_TOKEN')]) {
                    bat 'powershell -NoProfile -ExecutionPolicy Bypass -File ai-analysis\\run-impact-analysis.ps1'
                }
            }
        }
    }

    post {
        always {
            // Atura els processos que ha arrencat el pipeline
            bat returnStatus: true, script: 'if exist backend.pid (for /f %%p in (backend.pid) do taskkill /PID %%p /T /F)'
            bat returnStatus: true, script: 'if exist frontend.pid (for /f %%p in (frontend.pid) do taskkill /PID %%p /T /F)'

            archiveArtifacts allowEmptyArchive: true, artifacts: 'target/site/jacoco/**, frontend/coverage/**, newman-report/**, playwright/playwright-report/**, playwright/test-results/**, ai-analysis/reports/**, backend.log, backend.err.log, frontend.log, frontend.err.log'

            publishHTML(target: [reportName: 'JaCoCo', reportDir: 'target/site/jacoco', reportFiles: 'index.html',
                                 keepAll: true, allowMissing: true, alwaysLinkToLastBuild: true])
            publishHTML(target: [reportName: 'Newman', reportDir: 'newman-report', reportFiles: 'report.html',
                                 keepAll: true, allowMissing: true, alwaysLinkToLastBuild: true])
            publishHTML(target: [reportName: 'Playwright', reportDir: 'playwright/playwright-report', reportFiles: 'index.html',
                                 keepAll: true, allowMissing: true, alwaysLinkToLastBuild: true])
            publishHTML(target: [reportName: 'AI Impact Analysis', reportDir: 'ai-analysis/reports', reportFiles: 'impact-analysis.html',
                                 keepAll: true, allowMissing: true, alwaysLinkToLastBuild: true])
        }
        success { echo 'Pipeline completat correctament.' }
        failure { echo 'Pipeline FALLAT: revisa l\'etapa marcada en vermell.' }
    }
}