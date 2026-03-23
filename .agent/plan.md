# Project Plan

Build an Android app named 'xiaoyiStudy' (小艺学习). 

Key Features:
1. Photo Question Answering (拍题快答): Capture/upload problem images for AI-driven solutions.
2. Homework Correction (作业批改): Capture/upload homework images for AI-driven grading and correction.
3. AI Interactive Explanation (AI互动讲解): Socratic-style Q&A guidance for solving problems after photo capture.
4. Mistake Book (错题本): Stores mistakes from corrections and manual entries. Categorized by Math, Chinese, English, Physics, Chemistry, etc. Supports 'learning by analogy' (AI generates similar problems).
5. Knowledge Q&A (知识点问一问): Direct conversational Q&A with AI about knowledge points.
6. Grade Selection: Comprehensive range from Primary School to Postgraduate/All Subjects.
7. Learning Records: History of photo Q&A and homework corrections.
8. Feedback & Suggestions: User feedback mechanism.

UI Requirements:
- Follow Material Design 3.
- Vibrant and energetic color scheme.
- Bottom navigation: Home (首页), AI Teacher (AI老师), Q&A (问答), Me (我的).
- Homepage should feature large action cards for core features and a grid for the 'Toolbox' as seen in the provided image.

## Project Brief

# Project Brief: xiaoyiStudy (小艺学习)

## Features

1. **AI Photo Q&A & Homework Correction**: Users can capture images of problems or entire homework sheets to receive instant AI-driven solutions and grading.
2. **AI Interactive Explanation**: A Socratic-style dialogue system that guides students through the logic of a problem, helping them understand the "why" behind the answer.
3. **Smart Mistake Book (错题本)**: Automatically categorizes errors from corrections into subjects (Math, English, etc.) and uses AI to generate similar practice problems for reinforcement.
4. **Knowledge Point Chat**: A conversational interface for direct Q&A about academic concepts, supporting students from primary school through postgraduate levels.

## High-Level Technical Stack
- **Language**: Kotlin
- **UI Framework**: Jetpack Compose (Material Design 3, Edge-to-Edge)
- **Concurrency**: Kotlin Coroutines & Flow
- **Camera**: CameraX (for high-quality problem capture)
- **Networking**: Retrofit & OkHttp (for AI API integration)
- **Local Persistence**: Room Database (via **KSP**) for storing the Mistake Book and learning history
- **Serialization**: Moshi (via **KSP**)

## UI Design Image
![UI Design](file://C:/Users/Administrator/WorkBuddy/Claw/xiaoyiStudy/input_images/image_0.jpeg)

## Implementation Steps
**Total Duration:** 25m 20s

### Task_1_Foundation_Navigation: Initialize the project with Material 3 theming, energetic colors, and the core navigation structure. Set up the Room database for local storage and Retrofit for AI API communication.
- **Status:** COMPLETED
- **Updates:** Initial project structure with Material 3, Edge-to-Edge display, and bottom navigation (Home, AI Teacher, Q&A, Me) has been successfully implemented. Room Database, Retrofit, and Moshi (all using KSP) have been integrated and are ready for use. A professional adaptive app icon matching the education/AI theme has been created. Project builds successfully.
- **Acceptance Criteria:**
  - App displays a bottom navigation with four tabs: Home, AI Teacher, Q&A, and Me.
  - Material 3 theme with vibrant colors is implemented.
  - Room and Retrofit boilerplate is integrated.
  - Project builds successfully.
- **Duration:** 10m 15s

### Task_2_Home_Camera_AI: Implement the Home screen UI according to the design image. Integrate CameraX for capturing problems and homework, and connect to AI services for instant answers and corrections.
- **Status:** COMPLETED
- **Updates:** Home screen UI matching the design image has been implemented with Grade selection, large action cards (Photo Q&A, Homework Correction), and the Toolbox grid. CameraX has been integrated to allow users to capture problem and homework images. A simulated AI service provides interactive explanations and grading for the captured images, with a stylized Result screen showing step-by-step logic. Navigation has been updated to handle the camera and result screens. Project builds successfully.
- **Acceptance Criteria:**
  - Homepage features large action cards and a toolbox grid matching the design image.
  - Camera successfully captures images for Q&A and Homework Correction.
  - AI provides interactive explanations and grading.
  - The implemented UI must match the design provided in C:/Users/Administrator/WorkBuddy/Claw/xiaoyiStudy/input_images/image_0.jpeg.
- **Duration:** 9m 21s

### Task_3_MistakeBook_QA: Build the 'Smart Mistake Book' to store and categorize errors using Room. Implement the Knowledge Q&A conversational interface for academic concepts.
- **Status:** COMPLETED
- **Updates:** Smart Mistake Book and Knowledge Q&A features have been implemented. The Mistake Book correctly categorizes items by subject (Math, Chinese, etc.) and allows filtering. A 'Learning by Analogy' feature has been added to each mistake item to generate similar problems via AI. The Knowledge Q&A tab now supports a conversational interface with message bubbles and history persistence in the Room database. The UI maintains the Material 3 aesthetic and vibrant colors. Project builds successfully.
- **Acceptance Criteria:**
  - Mistake book correctly categorizes items by subject (Math, Chinese, etc.).
  - AI generates similar problems for practice in the mistake book.
  - Knowledge Q&A supports text-based conversational interaction.
  - All data persists correctly in the Room database.
- **Duration:** 5m 44s

### Task_4_History_Polish_Verify: Complete the Learning Records, Me screen, and Grade Selection features. Polish the UI with full Edge-to-Edge support, create an adaptive app icon, and perform a final stability check.
- **Status:** IN_PROGRESS
- **Acceptance Criteria:**
  - Learning history tracks photo Q&A and corrections.
  - Grade selection covers Primary to Postgraduate.
  - Adaptive app icon and Edge-to-Edge display are implemented.
  - Application is stable (no crashes) and meets all user requirements.
  - Build pass and app does not crash.
  - The implemented UI must match the design provided in C:/Users/Administrator/WorkBuddy/Claw/xiaoyiStudy/input_images/image_0.jpeg.
- **StartTime:** 2026-03-19 21:50:34 GMT+08:00

