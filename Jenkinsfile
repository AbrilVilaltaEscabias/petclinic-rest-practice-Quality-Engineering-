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
                    if (-not $jar) { throw "No s'ha trobat el JAR a target" }
                    $env:JENKINS_NODE_COOKIE = 'dontKillMe'
                    $p = Start-Process -FilePath java -ArgumentList '-jar', $jar.FullName `
                        -RedirectStandardOutput backend.log -RedirectStandardError backend.err `
                        -WindowStyle Hidden -PassThru
                    $p.Id | Out-File -Encoding ascii backend.pid

                    # Espera activa: repeteix la petició fins que el servei respongui (màxim 90 s)
                    $ok = $false
                    for ($i = 1; $i -le 45; $i++) {
                        try {
                            $r = Invoke-WebRequest -UseBasicParsing "$env:BACKEND_URL/actuator/health" -TimeoutSec 3
                            if ($r.StatusCode -eq 200) { $ok = $true; break }
                        } catch { }
                        if ($p.HasExited) { throw "El backend s'ha aturat. Mira backend.err" }
                        Start-Sleep -Seconds 2
                    }
                    if (-not $ok) { throw "El backend no ha respost a temps" }
                    Write-Host "Backend operatiu"
                '''
            }
        }

        stage('API tests: Newman') {
            when { expression { fileExists('postman/PetClinic.postman_collection.json') } }
            steps {
                bat 'newman run postman\\PetClinic.postman_collection.json -e postman\\Jenkins.postman_environment.json -r cli,htmlextra --reporter-htmlextra-export newman-report\\report.html'
            }
        }

        stage('Frontend: arrencada') {
            when { expression { fileExists('playwright/playwright.config.ts') } }
            steps {
                powershell '''
                    $env:JENKINS_NODE_COOKIE = 'dontKillMe'
                    $p = Start-Process -FilePath npx.cmd -ArgumentList 'ng', 'serve', '--port', '4200' `
                        -WorkingDirectory (Join-Path $PWD 'frontend') `
                        -RedirectStandardOutput frontend.log -RedirectStandardError frontend.err `
                        -WindowStyle Hidden -PassThru
                    $p.Id | Out-File -Encoding ascii frontend.pid

                    $ok = $false
                    for ($i = 1; $i -le 60; $i++) {
                        try {
                            $r = Invoke-WebRequest -UseBasicParsing $env:FRONTEND_URL -TimeoutSec 3
                            if ($r.StatusCode -eq 200) { $ok = $true; break }
                        } catch { }
                        Start-Sleep -Seconds 3
                    }
                    if (-not $ok) { throw "El frontend no ha respost a temps" }
                    Write-Host "Frontend operatiu"
                '''
            }
        }

        stage('E2E: Playwright') {
            when { expression { fileExists('playwright/playwright.config.ts') } }
            steps {
                dir('playwright') {
                    bat 'npm ci'
                    bat 'npx playwright install chromium'
                    bat 'npx playwright test'
                }
            }
        }
    }

    post {
        always {
            // Atura els processos que ha arrencat el pipeline
            bat returnStatus: true, script: 'if exist backend.pid (for /f %%p in (backend.pid) do taskkill /PID %%p /T /F)'
            bat returnStatus: true, script: 'if exist frontend.pid (for /f %%p in (frontend.pid) do taskkill /PID %%p /T /F)'

            archiveArtifacts allowEmptyArchive: true, artifacts: 'target/site/jacoco/**, frontend/coverage/**, newman-report/**, playwright/playwright-report/**, playwright/test-results/**, backend.log, backend.err'
            publishHTML(target: [reportName: 'JaCoCo', reportDir: 'target/site/jacoco', reportFiles: 'index.html',
                                 keepAll: true, allowMissing: true, alwaysLinkToLastBuild: true])
        }
        success { echo 'Pipeline completat correctament.' }
        failure { echo 'Pipeline FALLAT: revisa l\'etapa marcada en vermell.' }
    }
}
