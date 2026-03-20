package com.huawei.xiaoyistudy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.xiaoyistudy.ui.theme.PrimaryBlue
import com.huawei.xiaoyistudy.ui.viewmodel.UserViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradeSelectionScreen(
    userViewModel: UserViewModel,
    onBack: () -> Unit
) {
    val selectedGrade by userViewModel.selectedGrade.collectAsState()
    
    val gradeCategories = listOf(
        GradeCategory("小学", listOf("一年级", "二年级", "三年级", "四年级", "五年级", "六年级")),
        GradeCategory("初中", listOf("七年级", "八年级", "九年级")),
        GradeCategory("高中", listOf("高一", "高二", "高三")),
        GradeCategory("高等教育", listOf("研究生", "考研", "全学科"))
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("年级设置", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFFF8F9FA)),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            items(gradeCategories) { category ->
                GradeCategorySection(
                    category = category,
                    selectedGrade = selectedGrade,
                    onGradeSelected = { 
                        userViewModel.updateGrade(it)
                        onBack()
                    }
                )
            }
        }
    }
}

data class GradeCategory(val name: String, val grades: List<String>)

@Composable
fun GradeCategorySection(
    category: GradeCategory,
    selectedGrade: String,
    onGradeSelected: (String) -> Unit
) {
    Column {
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleMedium.copy(
                color = Color.Gray,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
        )
        
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 1.dp
        ) {
            Column {
                category.grades.forEachIndexed { index, grade ->
                    GradeItem(
                        grade = grade,
                        isSelected = selectedGrade == grade,
                        onClick = { onGradeSelected(grade) }
                    )
                    if (index < category.grades.size - 1) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = Color(0xFFF0F2F5))
                    }
                }
            }
        }
    }
}

@Composable
fun GradeItem(
    grade: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = grade,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (isSelected) PrimaryBlue else Color.Black,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
        )
        if (isSelected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = PrimaryBlue)
        }
    }
}
