terraform {
  required_version = ">= 1.17.0, < 2.0.0"
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 8.12"
    }
  }
  # State in a pre-created GCS bucket (versioning on): terraform init -backend-config="bucket=<name>"
  backend "gcs" {
    prefix = "garden-ui"
  }
}

provider "google" {
  project = var.project_id
  region  = var.region
}
