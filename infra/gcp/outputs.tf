# Copy these into the GitHub repository *variables* (Settings → Secrets and variables → Actions → Variables).
output "github_variables" {
  description = "Values for the GitHub Actions repository variables used by release.yml."
  value = {
    GCP_PROJECT_ID     = var.project_id
    GCP_PROJECT_NUMBER = data.google_project.this.number
    GCP_REGION         = var.region
    GKE_CLUSTER        = google_container_cluster.this.name
    AR_REPOSITORY      = google_artifact_registry_repository.images.repository_id
    WIF_PROVIDER       = google_iam_workload_identity_pool_provider.github.name
    DEPLOYER_SA        = google_service_account.deployer.email
    UI_STATIC_IP_NAME  = google_compute_global_address.ui.name
    ARMOR_POLICY       = google_compute_security_policy.armor.name
    SSL_POLICY         = google_compute_ssl_policy.modern.name
  }
}

output "ui_static_ip" {
  description = "Point the UI_DOMAIN A record at this address."
  value       = google_compute_global_address.ui.address
}
