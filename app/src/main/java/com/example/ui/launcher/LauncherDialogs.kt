package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ProjectItem
import com.example.ui.EditorViewModel

@Composable
fun NewProjectDialog(
    viewModel: EditorViewModel,
    onDismiss: () -> Unit,
) {
    var projectName by remember { mutableStateOf("MyAwesomeGame") }
    var templateType by remember { mutableStateOf("Blank 3D Scene") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E2229),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFB0B7C3),
        title = {
            Text("Create New Project", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFFFB800),
                        unfocusedBorderColor = Color(0xFF3E4654),
                        focusedLabelColor = Color(0xFFFFB800),
                        unfocusedLabelColor = Color(0xFFB0B7C3),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Template Type", fontSize = 14.sp, color = Color(0xFFB0B7C3), fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Blank 3D Scene", "Vehicle Sim", "ArchViz").forEach { t ->
                        val selected = templateType == t
                        Surface(
                            onClick = { templateType = t },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Color(0xFFFFB800) else Color(0xFF2A303C),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    t,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { viewModel.createNewProject(projectName, templateType) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB800)),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Create Project", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text("Cancel", color = Color(0xFFB0B7C3))
            }
        }
    )
}

@Composable
fun DeleteProjectDialog(
    project: ProjectItem,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E2229),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFB0B7C3),
        title = { Text("Delete Project?", fontWeight = FontWeight.Bold) },
        text = { Text("Are you sure you want to delete '${project.name}'? This action cannot be undone.") },
        confirmButton = {
            Button(
                onClick = { viewModel.confirmDeleteProject(project) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text("Cancel", color = Color(0xFFB0B7C3))
            }
        }
    )
}
