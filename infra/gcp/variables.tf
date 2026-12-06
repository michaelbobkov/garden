variable "project_id" {
  description = "GCP project id."
  type        = string
}

variable "region" {
  description = "Region for the GKE Autopilot cluster, Artifact Registry and the subnet."
  type        = string
  default     = "europe-west1"
}

variable "name" {
  description = "Base name for all resources."
  type        = string
  default     = "garden-ui"
  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,20}$", var.name))
    error_message = "name must be 3-21 chars, lowercase letters, digits and dashes."
  }
}

variable "github_repository" {
  description = "GitHub repository allowed to deploy via Workload Identity Federation, as owner/name."
  type        = string
  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.github_repository))
    error_message = "github_repository must look like owner/name."
  }
}

variable "github_deploy_environment" {
  description = "GitHub Actions environment whose jobs may impersonate the deployer (protect it with reviewers)."
  type        = string
  default     = "production"
}

variable "iap_members" {
  description = "Principals allowed through IAP, e.g. [\"group:platform@example.com\"]. Roles inside the app come from APP_OPERATOR_EMAILS."
  type        = list(string)
  validation {
    condition     = length(var.iap_members) > 0 && alltrue([for m in var.iap_members : can(regex("^(user|group|domain|serviceAccount):", m))])
    error_message = "iap_members must be non-empty IAM member strings (user:, group:, domain:, serviceAccount:)."
  }
}

variable "subnet_cidr" {
  description = "Primary range of the cluster subnet."
  type        = string
  default     = "10.10.0.0/20"
}

variable "armor_rate_limit_per_minute" {
  description = "Requests per minute per client IP before Cloud Armor throttles with 429."
  type        = number
  default     = 600
}

variable "deletion_protection" {
  description = "Protect the cluster from terraform destroy."
  type        = bool
  default     = true
}
